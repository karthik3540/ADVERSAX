package com.adversax.execution;

import com.adversax.domain.Fill;
import com.adversax.domain.Order;
import com.adversax.domain.Side;
import com.adversax.portfolio.Account;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Single-writer execution gateway. Once tracking starts, route every own fill through apply. */
public final class OrderTracker {
    public enum State { PENDING, LIVE, CANCEL_PENDING, AWAITING_FILLS, FILLED, CANCELED, REJECTED }

    private static final class Entry {
        final Order order;
        boolean wasAcknowledged;
        long filled;
        long leaves;
        State state = State.PENDING;

        Entry(Order order) {
            this.order = order;
            leaves = order.quantity();
        }
    }

    private final Account account;
    private final Map<Long, Entry> entries = new HashMap<>();
    private long liveBuys;
    private long liveSells;
    private long buyCash;
    private long sellFeeShortfall;
    private long pendingSellProceeds;

    public OrderTracker(Account account) { this.account = Objects.requireNonNull(account); }

    public Account account() { return account; }
    public long liveBuyLots() { return liveBuys; }
    public long liveSellLots() { return liveSells; }
    public long reservedBuyCash() { return buyCash; }
    public long reservedCash() { return Math.addExact(buyCash, sellFeeShortfall); }

    /** Every still-reserved lot can execute, including acknowledged but undelivered fills. */
    public boolean hasFeeCapacity(long additionalLots) {
        if (additionalLots < 0) return false;
        long fee = account.feePerLot();
        if (fee == 0) return true;
        long lotsAvailable = (Long.MAX_VALUE - account.fees()) / fee;
        // Subtract successively so the sum of opposite-side quantities need never be representable.
        return liveBuys <= lotsAvailable && liveSells <= lotsAvailable - liveBuys
                && additionalLots <= lotsAvailable - liveBuys - liveSells;
    }

    /** Positive credits from all reserved sales at their limit, the execution price for post-only makers. */
    public boolean hasCashHeadroom(Order order) {
        if (order.side() == Side.BUY) return true;
        try {
            long combined = Math.addExact(pendingSellProceeds, sellProceeds(order, order.quantity()));
            Math.addExact(account.cash(), combined);
            return true;
        } catch (ArithmeticException overflow) {
            return false;
        }
    }

    private long sellProceeds(Order order, long lots) {
        return Math.multiplyExact(Math.max(0, order.price() - account.feePerLot()), lots);
    }
    public long remaining(long id) { return entry(id).leaves; }
    public State state(long id) { return entry(id).state; }

    private Entry entry(long id) {
        Entry entry = entries.get(id);
        if (entry == null) throw new IllegalArgumentException("unknown order " + id);
        return entry;
    }

    public long buyCost(Order order) {
        if (order.side() != Side.BUY) throw new IllegalArgumentException("expected buy order");
        return Math.addExact(Math.multiplyExact(order.price(), order.quantity()),
                Math.multiplyExact(account.feePerLot(), order.quantity()));
    }

    /** Worst debit under the order limit, including fees on either side. */
    public long cashRequired(Order order) {
        if (order.side() == Side.BUY) return buyCost(order);
        long debitPerLot = Math.max(0, account.feePerLot() - order.price());
        return Math.multiplyExact(debitPerLot, order.quantity());
    }

    public void submit(Order order) {
        if (!order.owner().equals(account.owner()) || entries.containsKey(order.id()))
            throw new IllegalArgumentException("foreign owner or reused order ID");
        if (!hasFeeCapacity(order.quantity())) throw new ArithmeticException("cumulative fees could overflow");
        if (!hasCashHeadroom(order)) throw new ArithmeticException("sale proceeds could overflow cash");
        long debit = cashRequired(order);
        Math.addExact(reservedCash(), debit);
        if (order.side() == Side.BUY) {
            long newCash = Math.addExact(buyCash, debit);
            long newBuys = Math.addExact(liveBuys, order.quantity());
            buyCash = newCash;
            liveBuys = newBuys;
        } else {
            liveSells = Math.addExact(liveSells, order.quantity());
            sellFeeShortfall += debit;
            pendingSellProceeds += sellProceeds(order, order.quantity());
        }
        entries.put(order.id(), new Entry(order));
    }

    public void acknowledge(long id) {
        Entry entry = entry(id);
        if (entry.state == State.REJECTED) throw new IllegalStateException("acknowledgement after rejection");
        entry.wasAcknowledged = true;
        if (entry.state == State.PENDING) entry.state = State.LIVE;
    }

    public void requestCancel(long id) {
        Entry entry = entry(id);
        if (entry.state == State.PENDING || entry.state == State.LIVE) entry.state = State.CANCEL_PENDING;
        else if (entry.state != State.CANCEL_PENDING) throw new IllegalStateException("order cannot be canceled");
    }

    /** For ordered venue streams with all prior executions already delivered. */
    public void confirmCancel(long id) { confirmCancel(id, entry(id).filled); }

    /** Cumulative venue quantity permits cancellation acknowledgements to overtake fills. */
    public void confirmCancel(long id, long venueFilled) {
        Entry entry = entry(id);
        if (venueFilled < entry.filled || venueFilled > entry.order.quantity())
            throw new IllegalArgumentException("invalid venue cumulative fill quantity");
        if (entry.state != State.CANCEL_PENDING) {
            if ((entry.state == State.CANCELED || entry.state == State.AWAITING_FILLS || entry.state == State.FILLED)
                    && venueFilled == entry.filled + entry.leaves) return;
            throw new IllegalStateException("unexpected cancel acknowledgement");
        }
        long missing = venueFilled - entry.filled;
        release(entry, entry.leaves - missing);
        if (missing > 0) entry.state = State.AWAITING_FILLS;
        else entry.state = entry.filled == entry.order.quantity() ? State.FILLED : State.CANCELED;
    }

    public void reject(long id) {
        Entry entry = entry(id);
        if (entry.state == State.REJECTED) return;
        if ((entry.state != State.PENDING && entry.state != State.CANCEL_PENDING) || entry.filled != 0 || entry.wasAcknowledged)
            throw new IllegalStateException("unexpected submission rejection");
        release(entry, entry.leaves);
        entry.state = State.REJECTED;
    }

    public boolean apply(Fill fill) {
        Order order;
        if (account.owner().equals(fill.maker().owner())) order = fill.maker();
        else if (account.owner().equals(fill.taker().owner())) order = fill.taker();
        else return false;
        if (account.hasSettled(fill)) return false;
        Entry entry = entry(order.id());
        if (!entry.order.equals(order) || fill.quantity() > entry.leaves)
            throw new IllegalArgumentException("fill exceeds reservation or conflicts with order");
        account.apply(fill);
        release(entry, fill.quantity());
        entry.filled += fill.quantity();
        if (entry.leaves == 0) entry.state = entry.filled == order.quantity() ? State.FILLED : State.CANCELED;
        else if (entry.state == State.PENDING) entry.state = State.LIVE;
        return true;
    }

    private void release(Entry entry, long quantity) {
        // Buy reserves were admitted in full, so every partial release fits in a long.
        if (entry.order.side() == Side.BUY) {
            liveBuys -= quantity;
            buyCash -= quantity * entry.order.price() + quantity * account.feePerLot();
        } else {
            liveSells -= quantity;
            sellFeeShortfall -= quantity * Math.max(0, account.feePerLot() - entry.order.price());
            pendingSellProceeds -= sellProceeds(entry.order, quantity);
        }
        entry.leaves -= quantity;
    }
}
