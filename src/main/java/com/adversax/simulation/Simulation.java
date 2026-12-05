package com.adversax.simulation;

import com.adversax.domain.*;
import com.adversax.adapter.MarketFeed;
import com.adversax.exchange.Book;
import com.adversax.execution.OrderTracker;
import com.adversax.portfolio.Account;
import com.adversax.risk.Risk;
import com.adversax.strategy.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongConsumer;
import java.util.function.IntFunction;

/** One writer per run. Participant inputs and private tape state never cross the strategy interface. */
public final class Simulation {
    private static final String MAKER = "adversax";
    private final Config cfg;
    private final Book book = new Book();
    private final MarketFeed feed = new MarketFeed(0);
    private final Account account;
    private final OrderTracker tracker;
    private final Risk risk;
    private final Strategy strategy;
    private final IntFunction<Tape.Interval> intervals;
    private final List<Long> external = new ArrayList<>();
    private final List<Long> rivalOrders = new ArrayList<>();
    private final Rival rival;
    private final List<Long> ours = new ArrayList<>();
    private final LongConsumer timer;
    private final LegacyAttribution attribution;
    private int cancelDue;
    private long sequence, mark = 10000, previousVolume, intervalVolume, filledLots, submitted, quoted, rejected;
    private long peak, drawdown, peakInventory, capture, markout, stepSignedLots, stepCapture;
    private boolean halted;

    private Simulation(Config cfg, LongConsumer timer, IntFunction<Tape.Interval> intervals, LegacyAttribution attribution) {
        this.cfg = cfg;
        this.timer = timer;
        this.attribution = attribution;
        account = new Account(MAKER, cfg.cash(), cfg.fee());
        tracker = new OrderTracker(account);
        risk = new Risk(cfg.limit(), cfg.size(), 100_000_000L, 0);
        strategy = Strategies.create(cfg.strategy(), cfg.halfSpread(), cfg.size(), cfg.steps(), cfg.fee());
        this.intervals = intervals;
        rival = cfg.scenario().equals("competitive") ? new Rival(cfg) : null;
        peak = cfg.cash();
    }
    public static Result run(Config config) { return run(config, null); }

    public static Result run(Config config, LongConsumer decisionNanos) {
        return new Simulation(config, decisionNanos, new Tape(config)::next, null).run();
    }

    static Result replay(Config config, IntFunction<Tape.Interval> intervals) {
        return new Simulation(config, null, intervals, null).run();
    }

    static Result audit(Config config, IntFunction<Tape.Interval> intervals, LegacyAttribution attribution) {
        return new Simulation(config, null, intervals, attribution).run();
    }
    private Result run() {
        int closingBidWidth = 1, closingAskWidth = 1;
        for (int step = 0; step < cfg.steps(); step++) {
            Tape.Interval interval = intervals.apply(step);
            closingBidWidth = interval.bidWidth();
            closingAskWidth = interval.askWidth();
            stepSignedLots = 0;
            stepCapture = 0;
            intervalVolume = 0;
            if (step >= cancelDue) withdraw();
            for (long id : rivalOrders) if (book.cancel(id)) rival.cancel(id);
            rivalOrders.clear();
            for (long id : external) book.cancel(id);
            external.clear();
            if (interval.connected()) {
                externalQuote("liquidity", Side.BUY, mark - interval.bidWidth(), interval.bidDepth());
                externalQuote("liquidity", Side.SELL, mark + interval.askWidth(), interval.askDepth());
            }
            Market opening = new Market(step, book.bestBid(), book.bestAsk(), book.bidDepth(), book.askDepth(), previousVolume);
            var observation = interval.connected() ? feed.snapshot(step, opening, step) : feed.disconnect();
            if (attribution != null) observation.ifPresent(attribution::observe);
            Quotes rivalQuotes = rival == null ? null : observation.map(rival::quote).orElse(null);
            boolean rivalFirst = ((step + interval.priorityOffset()) & 1) == 0;
            if (rivalFirst && rivalQuotes != null) postRival(rivalQuotes, step);
            if (ours.isEmpty() && !halted && observation.isPresent()) {
                var market = observation.orElseThrow();
                long start = timer == null ? 0 : System.nanoTime();
                Quotes quotes = strategy.quote(market, account.inventory());
                if (attribution != null) attribution.decision(quotes);
                if (timer != null) timer.accept(System.nanoTime() - start);
                quote(Side.BUY, quotes.bid(), quotes.bidSize(), step);
                quote(Side.SELL, quotes.ask(), quotes.askSize(), step);
                int delay = cfg.latency() + (cfg.scenario().equals("latency") && step % 40 < 12 ? 4 : 0);
                cancelDue = step + 1 + delay;
                // Quotes remain matchable while their refresh/cancel message is in transit.
                for (long id : ours) tracker.requestCancel(id);
            }
            if (!rivalFirst && rivalQuotes != null) postRival(rivalQuotes, step);
            if (tracker.liveBuyLots() + tracker.liveSellLots() > 0) quoted++;
            int size = interval.signedSize();
            Side direction = size > 0 ? Side.BUY : Side.SELL;
            long sweepLimit = size > 0 ? mark + cfg.sweepTicks() : mark - cfg.sweepTicks();
            Order flow = new Order(++sequence,"flow",direction, sweepLimit, Math.abs(size));
            for (Fill fill : book.submit(flow)) {
                settle(fill);
            }
            book.cancel(flow.id()); // IOC residual
            previousVolume = intervalVolume;
            long nextMark = Math.max(1000, Math.min(1_000_000, mark + interval.move()));
            if (attribution != null) attribution.closeStep(nextMark - mark);
            markout += stepCapture + stepSignedLots * (nextMark - mark);
            mark = nextMark;
            long equity = account.equity(mark);
            peak = Math.max(peak, equity);
            drawdown = Math.max(drawdown, peak - equity);
            if (drawdown >= cfg.stopLoss()) halted = true;
        }
        withdraw();
        long position = account.inventory();
        long exitCost = Math.abs(position) * ((position > 0 ? closingBidWidth : closingAskWidth) + cfg.fee());
        long pnl = account.pnl(mark);
        Result result = new Result(pnl,pnl-exitCost,drawdown,peakInventory,filledLots,submitted,quoted,
                markout,filledLots,account.fees(),capture,account.cash(),position,mark,rejected,halted);
        if (attribution != null) attribution.closeRun(result, closingBidWidth, closingAskWidth);
        return result;
    }
    private void externalQuote(String owner, Side side, long price, long size) {
        Order order = new Order(++sequence,owner,side,price,size);
        book.submit(order).forEach(this::settle);
        external.add(order.id());
    }
    private void quote(Side side,long price,long quantity,long step) {
        if (quantity == 0) return;
        Order order = new Order(++sequence,MAKER,side,price,quantity);
        boolean crosses = side == Side.BUY ? price >= book.bestAsk() : price <= book.bestBid();
        if (crosses || !risk.allows(order,tracker,step,step)) {
            rejected++;
            return;
        }
        tracker.submit(order);
        book.submit(order).forEach(this::settle);
        tracker.acknowledge(order.id());
        ours.add(order.id());
        submitted += quantity;
    }
    private void settle(Fill fill) {
        intervalVolume += fill.taker().side() == Side.BUY ? fill.quantity() : -fill.quantity();
        if (rival != null) rival.settle(fill);
        if (!tracker.apply(fill)) return;
        if (attribution != null) attribution.fill(fill, mark);
        Side side = fill.maker().owner().equals(MAKER) ? fill.maker().side() : fill.taker().side();
        long signed = side == Side.BUY ? fill.quantity() : -fill.quantity();
        long edge = signed * (mark - fill.price());
        stepCapture += edge;
        capture += edge;
        stepSignedLots += signed;
        filledLots += fill.quantity();
        peakInventory = Math.max(peakInventory, Math.abs(account.inventory()));
        if (peakInventory > cfg.limit()) throw new IllegalStateException("inventory breach");
    }
    private void withdraw() {
        for (long id : ours) {
            if (book.cancel(id)) tracker.confirmCancel(id);
            if (tracker.remaining(id) != 0) throw new IllegalStateException("unreconciled order");
        }
        ours.clear();
    }

    private void postRival(Quotes q, long step) {
        rivalSide(Side.BUY, q.bid(), q.bidSize(), step);
        rivalSide(Side.SELL, q.ask(), q.askSize(), step);
    }

    private void rivalSide(Side side, long price, long qty, long step) {
        if (qty == 0 || (side == Side.BUY ? price >= book.bestAsk() : price <= book.bestBid())) return;
        Order order = new Order(++sequence, "rival", side, price, qty);
        if (!rival.submit(order, step)) return;
        book.submit(order).forEach(this::settle);
        rivalOrders.add(order.id());
    }
}
