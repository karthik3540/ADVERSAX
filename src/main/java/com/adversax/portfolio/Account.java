package com.adversax.portfolio;

import com.adversax.domain.Fill;
import com.adversax.domain.Order;
import com.adversax.domain.Side;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Single-writer ledger for one owner, one instrument and one execution ID namespace. */
public final class Account {
    private record Executed(Order order, long quantity) {}

    private final String owner;
    private final long initialCash;
    private final long feePerLot;
    private final Map<Long, Fill> executions = new HashMap<>();
    private final Map<Long, Executed> byOrder = new HashMap<>();
    private long cash;
    private long inventory;
    private long fees;

    public Account(String owner, long initialCash, long feePerLot) {
        this.owner = Objects.requireNonNull(owner);
        if (owner.isBlank() || feePerLot < 0) throw new IllegalArgumentException("invalid account");
        this.initialCash = initialCash;
        this.cash = initialCash;
        this.feePerLot = feePerLot;
    }

    public String owner() { return owner; }
    public long cash() { return cash; }
    public long inventory() { return inventory; }
    public long fees() { return fees; }
    public long feePerLot() { return feePerLot; }

    public boolean hasSettled(Fill fill) {
        Fill previous = executions.get(fill.id());
        if (previous != null && !previous.equals(fill))
            throw new IllegalArgumentException("conflicting execution ID");
        return previous != null;
    }

    /** Returns true on a new settlement, false on exact replay or unrelated execution. */
    public boolean apply(Fill fill) {
        Objects.requireNonNull(fill);
        Order order;
        if (owner.equals(fill.maker().owner())) order = fill.maker();
        else if (owner.equals(fill.taker().owner())) order = fill.taker();
        else return false;

        if (hasSettled(fill)) return false;
        Executed prior = byOrder.get(order.id());
        if (prior != null && !prior.order().equals(order))
            throw new IllegalArgumentException("conflicting order ID");
        long filled = Math.addExact(prior == null ? 0 : prior.quantity(), fill.quantity());
        if (filled > order.quantity()) throw new IllegalArgumentException("overfill");

        long notional = Math.multiplyExact(fill.price(), fill.quantity());
        long fee = Math.multiplyExact(feePerLot, fill.quantity());
        long cashChange = Math.subtractExact(order.side() == Side.BUY ? -notional : notional, fee);
        long newCash = Math.addExact(cash, cashChange);
        long inventoryChange = order.side() == Side.BUY ? fill.quantity() : -fill.quantity();
        long newInventory = Math.addExact(inventory, inventoryChange);
        long newFees = Math.addExact(fees, fee);

        executions.put(fill.id(), fill);
        byOrder.put(order.id(), new Executed(order, filled));
        cash = newCash;
        inventory = newInventory;
        fees = newFees;
        return true;
    }

    public long equity(long mark) {
        if (mark <= 0) throw new IllegalArgumentException("nonpositive valuation mark");
        return Math.addExact(cash, Math.multiplyExact(inventory, mark));
    }

    public long pnl(long mark) { return Math.subtractExact(equity(mark), initialCash); }
}
