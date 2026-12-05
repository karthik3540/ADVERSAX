package com.adversax.exchange;

import com.adversax.domain.Fill;
import com.adversax.domain.Order;
import com.adversax.domain.Side;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/** Single-instrument, single-writer limit order book with cancel-aggressor self-trade prevention. */
public final class Book {
    private static final class Level {
        final Map<Long, Resting> queue = new LinkedHashMap<>();
        long depth;
    }

    private static final class Resting {
        final Order order;
        final Level level;
        long remaining;

        Resting(Order order, Level level, long remaining) {
            this.order = order;
            this.level = level;
            this.remaining = remaining;
        }
    }

    private final NavigableMap<Long, Level> bids = new TreeMap<>(Comparator.reverseOrder());
    private final NavigableMap<Long, Level> asks = new TreeMap<>();
    private final Map<Long, Resting> live = new HashMap<>();
    private final Set<Long> accepted = new HashSet<>();
    private long lastFillId;

    public List<Fill> submit(Order order) {
        Objects.requireNonNull(order);
        if (accepted.contains(order.id()))
            throw new IllegalArgumentException("order ID was already accepted: " + order.id());

        // Plan before mutation so an unrepresentable depth or execution ID rejects the whole submission.
        long left = order.quantity();
        long nextFillId = lastFillId;
        var fills = new ArrayList<Fill>();
        var opposite = order.side() == Side.BUY ? asks : bids;
        var levels = opposite.headMap(order.price(), true).values();
        match:
        for (Level level : levels) {
            for (Resting maker : level.queue.values()) {
                if (maker.order.owner().equals(order.owner())) {
                    left = 0; // Cancel only the incoming remainder. Earlier price-time matches stand.
                    break match;
                }
                long executed = Math.min(left, maker.remaining);
                nextFillId = Math.incrementExact(nextFillId);
                fills.add(new Fill(nextFillId, maker.order, order, maker.order.price(), executed));
                left -= executed;
                if (left == 0) break match;
            }
        }

        NavigableMap<Long, Level> own = levelsFor(order.side());
        Level destination = own.get(order.price());
        long depthAfter = left;
        if (left > 0 && destination != null)
            depthAfter = Math.addExact(destination.depth, left);

        accepted.add(order.id());
        for (Fill fill : fills) reduce(live.get(fill.maker().id()), fill.quantity());
        lastFillId = nextFillId;
        if (left > 0) {
            if (destination == null) {
                destination = new Level();
                own.put(order.price(), destination);
            }
            var resting = new Resting(order, destination, left);
            destination.queue.put(order.id(), resting);
            destination.depth = depthAfter;
            live.put(order.id(), resting);
        }
        return List.copyOf(fills);
    }

    public boolean cancel(long id) {
        Resting resting = live.get(id);
        if (resting == null) return false;
        reduce(resting, resting.remaining);
        return true;
    }

    private void reduce(Resting resting, long quantity) {
        resting.level.depth -= quantity;
        resting.remaining -= quantity;
        if (resting.remaining == 0) {
            long id = resting.order.id();
            resting.level.queue.remove(id);
            live.remove(id);
            if (resting.level.queue.isEmpty())
                levelsFor(resting.order.side()).remove(resting.order.price());
        }
    }

    private NavigableMap<Long, Level> levelsFor(Side side) {
        return side == Side.BUY ? bids : asks;
    }

    public long remaining(long id) {
        Resting resting = live.get(id);
        return resting == null ? 0 : resting.remaining;
    }

    /** Visible lots with superior price-time priority to an acknowledged resting order. */
    public long ahead(long id) {
        Resting resting = live.get(id);
        if (resting == null) return 0;
        long lots = 0;
        for (Level better : levelsFor(resting.order.side()).headMap(resting.order.price(), false).values())
            lots = Math.addExact(lots, better.depth);
        for (Resting peer : resting.level.queue.values()) {
            if (peer == resting) return lots;
            lots = Math.addExact(lots, peer.remaining);
        }
        throw new IllegalStateException("live order missing from level");
    }

    public long bestBid() { return bids.isEmpty() ? 0 : bids.firstKey(); }
    public long bestAsk() { return asks.isEmpty() ? 0 : asks.firstKey(); }
    public long bidDepth() { return depthAtBest(bids); }
    public long askDepth() { return depthAtBest(asks); }

    private static long depthAtBest(NavigableMap<Long, Level> side) {
        var first = side.firstEntry();
        return first == null ? 0 : first.getValue().depth;
    }
}
