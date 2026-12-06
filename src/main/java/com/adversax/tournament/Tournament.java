package com.adversax.tournament;

import com.adversax.domain.Fill;
import com.adversax.domain.Order;
import com.adversax.domain.Side;
import com.adversax.exchange.Book;
import com.adversax.execution.OrderTracker;
import com.adversax.portfolio.Account;
import com.adversax.risk.Risk;
import com.adversax.strategy.EdgePolicy;
import com.adversax.strategy.ThinGuard;
import com.adversax.strategy.Market;
import com.adversax.strategy.Quotes;
import com.adversax.strategy.Strategies;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.SplittableRandom;
import java.util.function.Consumer;

/** Single-writer venue. Every decision in an interval observes one immutable common snapshot. */
public final class Tournament {
    private static final long CASH = 1_000_000;
    private static final int CAP = 30;
    private static final int LOTS = 4;
    private static final long STOP = 10_000;
    private static final Risk RISK = new Risk(CAP, LOTS, 10_000_000, 0);

    public record Entrant(String name, QuotePolicy policy, boolean forceRefresh) {
        public Entrant {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("empty entrant name");
            Objects.requireNonNull(policy);
        }
    }

    private static final class Slot {
        Order order;
        boolean pending, cancelling;
    }

    private static final class Seat {
        final Entrant entrant;
        final Account ledger;
        final OrderTracker tracker;
        final Slot bid = new Slot(), ask = new Slot();
        long filled, stepSigned, adverse, peak = CASH, drawdown, peakInventory;
        long submissions, rejects, quoted, retained;
        boolean halted;

        Seat(Entrant entrant, int index, int fee) {
            this.entrant = entrant;
            ledger = new Account("seat-" + index, CASH, fee);
            tracker = new OrderTracker(ledger);
        }

        Slot slot(Side side) { return side == Side.BUY ? bid : ask; }

        void mark(long price) {
            long equity = ledger.equity(price);
            peak = Math.max(peak, equity);
            drawdown = Math.max(drawdown, peak - equity);
            if (drawdown >= STOP) halted = true;
        }
    }

    private record Message(int due, long sequence, Seat seat, Side side, boolean cancel) {}
    private record Desired(Seat seat, Quotes quote) {}

    private final Rules rules;
    private final Consumer<Fill> tradeObserver;
    private final Book book = new Book();
    private final List<Seat> seats = new ArrayList<>();
    private final Map<String, Seat> owners = new HashMap<>();
    private final List<Long> background = new ArrayList<>();
    private final PriorityQueue<Message> messages = new PriorityQueue<>(
            Comparator.comparingInt(Message::due).thenComparingLong(Message::sequence));
    private final SplittableRandom flow, lottery;
    private long price = 10_000, publicSignedVolume, orderId, messageSeq;
    private int step, trend = 1;

    private Tournament(Rules rules, List<Entrant> entries, Consumer<Fill> tradeObserver) {
        this.rules = Objects.requireNonNull(rules);
        this.tradeObserver = Objects.requireNonNull(tradeObserver);
        if (entries.isEmpty() || entries.size() > 32) throw new IllegalArgumentException("1 to 32 seats required");
        for (Entrant entry : entries) {
            var seat = new Seat(entry, seats.size(), rules.fee());
            seats.add(seat);
            owners.put(seat.ledger.owner(), seat);
        }
        flow = new SplittableRandom(rules.seed());
        lottery = new SplittableRandom(rules.seed() ^ 0x782392133add1c31L);
    }

    public static List<Standing> run(Rules rules, List<String> strategies) {
        List<Entrant> entries = new ArrayList<>();
        for (String name : strategies) {
            QuotePolicy policy;
            if (name.equals("thin-guard") || name.equals("thin-guard-mild"))
                policy = new ThinGuard(rules.fee(), name.equals("thin-guard-mild") ? 2 : 1);
            else if (name.startsWith("v2")) policy = new EdgePolicy(name, rules.fee())::quote;
            else {
                var old = Strategies.create(name, 3, LOTS, rules.steps(), rules.fee());
                policy = (m, i, b, bl, a, al, bq, aq) -> old.quote(m, i);
            }
            entries.add(new Entrant(name, policy, name.equals("v2-no-queue")));
        }
        return play(rules, entries);
    }

    /** Supply independently constructed policies to run additional models under exactly the same rules. */
    public static List<Standing> play(Rules rules, List<Entrant> entrants) {
        return play(rules, entrants, ignored -> {});
    }

    static List<Standing> play(Rules rules, List<Entrant> entrants, Consumer<Fill> tradeObserver) {
        return new Tournament(rules, List.copyOf(entrants), tradeObserver).run();
    }

    private List<Standing> run() {
        for (step = 0; step < rules.steps(); step++) {
            for (Seat seat : seats) seat.stepSigned = 0;
            refreshBackground();
            deliver();
            var snapshot = new Market(step, book.bestBid(), book.bestAsk(), book.bidDepth(), book.askDepth(), publicSignedVolume);
            publicSignedVolume = 0;
            var decisions = new ArrayList<Desired>();
            for (Seat seat : seats) {
                if (snapshot.bid() > 0 && snapshot.ask() > snapshot.bid())
                    seat.mark(snapshot.bid() + (snapshot.ask() - snapshot.bid()) / 2);
                var quotes = seat.halted ? new Quotes(0, 0, 0, 0) : decide(seat, snapshot);
                decisions.add(new Desired(seat, quotes));
            }
            // Randomize simultaneous entrants only after freezing every participant's inputs.
            for (int i = decisions.size() - 1; i > 0; i--) {
                int j = lottery.nextInt(i + 1);
                var tmp = decisions.get(i);
                decisions.set(i, decisions.get(j));
                decisions.set(j, tmp);
            }
            for (Desired d : decisions) {
                request(d.seat(), Side.BUY, d.quote().bid(), d.quote().bidSize());
                deliver();
                request(d.seat(), Side.SELL, d.quote().ask(), d.quote().askSize());
                deliver();
            }
            for (Seat s : seats)
                if (live(s.bid) > 0 || live(s.ask) > 0) s.quoted++;
            tradeAndMark();
        }
        cancelAtClose();
        return seats.stream().map(this::finish).toList();
    }

    private long live(Slot slot) {
        return slot.order == null ? 0 : book.remaining(slot.order.id());
    }

    private Quotes decide(Seat seat, Market m) {
        long b = live(seat.bid), a = live(seat.ask);
        return Objects.requireNonNull(seat.entrant.policy().quote(m, seat.ledger.inventory(),
                b == 0 ? 0 : seat.bid.order.price(), b, a == 0 ? 0 : seat.ask.order.price(), a,
                b == 0 ? 0 : book.ahead(seat.bid.order.id()), a == 0 ? 0 : book.ahead(seat.ask.order.id())));
    }

    private void request(Seat seat, Side side, long limit, long qty) {
        Slot slot = seat.slot(side);
        if (slot.pending || slot.cancelling) return;
        if (slot.order != null) {
            if (!seat.entrant.forceRefresh() && qty > 0 && limit == slot.order.price()
                    && qty == live(slot)) {
                seat.retained++;
                return;
            }
            seat.tracker.requestCancel(slot.order.id());
            slot.cancelling = true;
            if (rules.cancelDelay() > 0) {
                schedule(seat, side, true, rules.cancelDelay());
                return;
            }
            cancel(seat, slot);
        }
        if (qty == 0) return;
        if (qty < 0 || qty > LOTS || limit < 1 || limit > 2_000_000) {
            seat.rejects++;
            return;
        }
        Order order = new Order(++orderId, seat.ledger.owner(), side, limit, qty);
        if (!RISK.allows(order, seat.tracker, step, step)) {
            seat.rejects++;
            return;
        }
        seat.tracker.submit(order);
        assertRisk(seat);
        slot.order = order;
        slot.pending = true;
        seat.submissions++;
        schedule(seat, side, false, rules.submitDelay());
    }

    private void schedule(Seat seat, Side side, boolean cancel, int delay) {
        messages.add(new Message(step + delay, ++messageSeq, seat, side, cancel));
    }

    private void deliver() {
        while (!messages.isEmpty() && messages.peek().due() <= step) {
            Message m = messages.remove();
            Seat seat = m.seat();
            Slot slot = seat.slot(m.side());
            if (m.cancel()) {
                cancel(seat, slot);
                continue;
            }
            Order order = slot.order;
            slot.pending = false;
            boolean crosses = m.side() == Side.BUY ? book.bestAsk() > 0 && order.price() >= book.bestAsk()
                    : order.price() <= book.bestBid();
            if (seat.halted || crosses) {
                seat.tracker.reject(order.id());
                slot.order = null;
                seat.rejects++;
            } else {
                seat.tracker.acknowledge(order.id());
                if (!book.submit(order).isEmpty()) throw new IllegalStateException("post-only fill");
            }
            assertRisk(seat);
        }
    }

    private void cancel(Seat seat, Slot slot) {
        if (slot.order != null) {
            book.cancel(slot.order.id());
            seat.tracker.confirmCancel(slot.order.id());
        }
        slot.order = null;
        slot.cancelling = false;
        assertRisk(seat);
    }

    private void refreshBackground() {
        for (long id : background) book.cancel(id);
        background.clear();
        int width = 1 + flow.nextInt(3);
        for (int level = 0; level < 3; level++) {
            for (Side side : Side.values()) {
                long offset = width + level * 2L;
                long limit = side == Side.BUY ? price - offset : price + offset;
                long lots = 1 + flow.nextInt(rules.depth());
                Order o = new Order(++orderId, "background", side, limit, lots);
                for (Fill fill : book.submit(o)) settle(fill);
                background.add(o.id());
            }
        }
    }

    private void tradeAndMark() {
        if (flow.nextInt(100) < 20) trend = -trend;
        int move = trend * flow.nextInt(rules.volatility() + 1) + flow.nextInt(-1, 2);
        int noiseSign = flow.nextBoolean() ? 1 : -1;
        int direction = flow.nextInt(100) < rules.informedPct() && move != 0 ? Integer.signum(move) : noiseSign;
        int lots = 1 + flow.nextInt(2 * rules.depth() + 4);
        Order ioc = new Order(++orderId, "ioc", direction > 0 ? Side.BUY : Side.SELL,
                price + (long) direction * rules.sweep(), lots);
        for (Fill fill : book.submit(ioc)) settle(fill);
        book.cancel(ioc.id());
        long nextPrice = Math.max(1000, Math.min(1_000_000, price + move));
        for (Seat s : seats) {
            s.adverse += s.stepSigned * (price - nextPrice);
        }
        price = nextPrice;
    }

    private void settle(Fill fill) {
        tradeObserver.accept(fill);
        publicSignedVolume += fill.taker().side() == Side.BUY ? fill.quantity() : -fill.quantity();
        for (Order o : List.of(fill.maker(), fill.taker())) {
            Seat seat = owners.get(o.owner());
            if (seat == null) continue;
            if (!seat.tracker.apply(fill)) throw new IllegalStateException("duplicate venue execution");
            seat.entrant.policy().onFill(step, o.side(), fill.price(), fill.quantity());
            long quantity = fill.quantity();
            seat.filled += quantity;
            seat.stepSigned += o.side() == Side.BUY ? quantity : -quantity;
            seat.peakInventory = Math.max(seat.peakInventory, Math.abs(seat.ledger.inventory()));
            assertRisk(seat);
            Slot slot = seat.slot(o.side());
            if (!slot.cancelling && seat.tracker.remaining(o.id()) == 0) slot.order = null;
        }
    }

    private static void assertRisk(Seat seat) {
        long inventory = seat.ledger.inventory();
        if (inventory + seat.tracker.liveBuyLots() > CAP || inventory - seat.tracker.liveSellLots() < -CAP
                || seat.ledger.cash() < seat.tracker.reservedCash())
            throw new IllegalStateException("cash or reserved position boundary violated");
    }

    /** Closing auction first expires in-flight entries and all live liquidity, with no new matches. */
    private void cancelAtClose() {
        messages.clear();
        for (Seat seat : seats) {
            for (Slot slot : List.of(seat.bid, seat.ask)) {
                if (slot.order == null) continue;
                if (slot.pending) {
                    seat.tracker.reject(slot.order.id());
                    slot.pending = false;
                    slot.order = null;
                } else {
                    if (!slot.cancelling) seat.tracker.requestCancel(slot.order.id());
                    cancel(seat, slot);
                }
            }
            if (seat.tracker.liveBuyLots() != 0 || seat.tracker.liveSellLots() != 0 || seat.tracker.reservedCash() != 0)
                throw new IllegalStateException("outstanding exposure at close");
        }
    }

    private Standing finish(Seat s) {
        long position = s.ledger.inventory();
        long cost = liquidationCost(position, rules.depth(), rules.fee());
        long equity = s.ledger.equity(price) - cost;
        long drawdown = Math.max(s.drawdown, s.peak - equity);
        return new Standing(s.entrant.name(), equity - CASH, drawdown, s.peakInventory, s.filled, s.adverse,
                0, s.ledger.fees(), s.quoted, s.retained, s.submissions, s.rejects, position, cost);
    }

    static long liquidationCost(long position, int depth, int fee) {
        long lots = Math.abs(position);
        long cost = 0;
        for (int level = 1; lots > 0; level++) {
            long executed = Math.min(depth, lots);
            cost += executed * (level + fee);
            lots -= executed;
        }
        return cost;
    }
}
