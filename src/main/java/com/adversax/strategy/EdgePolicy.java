package com.adversax.strategy;

import java.util.Set;

/** Causal expected-value policy for one participant and instrument. Calls are ordered by venue step. */
public final class EdgePolicy {
    public static final Set<String> NAMES = Set.of("v2", "v2-no-microprice", "v2-no-ofi", "v2-no-toxicity",
            "v2-no-inventory", "v2-no-spread", "v2-no-size", "v2-no-fee", "v2-no-fill", "v2-no-queue",
            "v2-no-regime");
    private static final int MAX_SIZE = 4;
    private static final int[] FROM_BEST = {-3, -2, -1, 0, 1, 2, 3};
    private static final Choice NONE = new Choice(0, 0, 0);
    private record Choice(long price, long size, double value) {}
    private final String disabledChannel;
    private final int fee;
    private final Signals signals = new Signals();
    private Market previous;
    private long latestStep = -1;
    private double buyFrequency = 0.45, sellFrequency = 0.45;
    private double meanBuys = 4, meanSells = 4;
    private double askAdverse = 0.2, bidAdverse = 0.2;
    private double recentMove = 1;
    private double fairShift, regime;

    public EdgePolicy(String name, int fee) {
        if (!NAMES.contains(name) || fee < 0) throw new IllegalArgumentException("invalid edge policy or fee");
        disabledChannel = name.equals("v2") ? "" : name.substring("v2-no-".length());
        this.fee = fee;
    }

    public Quotes quote(Market m, long inventory, long bid, long bidLeaves, long ask, long askLeaves,
                        long bidAhead, long askAhead) {
        if (m.step() <= latestStep) return Quotes.EMPTY;
        latestStep = m.step();
        if (!m.usable() || bidAhead < 0 || askAhead < 0 || !validResting(bid, bidLeaves)
                || !validResting(ask, askLeaves)) return Quotes.EMPTY;
        observe(m);
        Choice buy = side(m, inventory, 1, bid, bidLeaves, bidAhead);
        Choice sell = side(m, inventory, -1, ask, askLeaves, askAhead);
        return Quotes.passive(buy.price, sell.price, buy.size, sell.size, m);
    }

    private static boolean validResting(long price, long leaves) {
        return price >= 0 && leaves >= 0 && leaves <= MAX_SIZE && (price == 0) == (leaves == 0);
    }

    private boolean enabled(String channel) { return !disabledChannel.equals(channel); }

    private void observe(Market m) {
        signals.observe(m);
        long signed = m.signedVolume();
        buyFrequency = 0.85 * buyFrequency + (signed > 0 ? 0.15 : 0);
        sellFrequency = 0.85 * sellFrequency + (signed < 0 ? 0.15 : 0);
        if (signed > 0) meanBuys += 0.15 * (signed - meanBuys);
        if (signed < 0) meanSells += 0.15 * (-(double) signed - meanSells);
        if (previous != null) {
            double change = (m.midpointFloor() - previous.midpointFloor()) + Signals.fraction(m) - Signals.fraction(previous);
            double perStep = change / (m.step() - previous.step());
            recentMove += 0.35 * (Math.min(12, Math.abs(perStep)) - recentMove);
            if (signed > 0) askAdverse += 0.2 * (clamp(perStep, 0, 8) - askAdverse);
            if (signed < 0) bidAdverse += 0.2 * (clamp(-perStep, 0, 8) - bidAdverse);
        }
        previous = m;
        double micro = enabled("microprice") ? 0.5 * signals.micropriceOffset(m) : 0;
        double ofi = enabled("ofi") ? 1.5 * signals.flow() : 0;
        fairShift = clamp(micro + ofi, -3, 3);
        regime = enabled("regime") ? clamp(0.75 + 0.25 * recentMove + Math.abs(buyFrequency - sellFrequency), 0.75, 3) : 1;
    }

    private Choice side(Market m, long inventory, int sign, long resting, long leaves, long ahead) {
        long touch = sign > 0 ? m.bid() : m.ask();
        if (!enabled("spread")) {
            long rounded = m.midpointFloor() + (sign < 0 && Signals.fraction(m) > 0 ? 1 : 0);
            return atPrice(m, inventory, sign, shifted(rounded, -sign * 2), resting, leaves, ahead, NONE);
        }
        Choice best = NONE;
        if (leaves > 0) best = atPrice(m, inventory, sign, resting, resting, leaves, ahead, best);
        for (int delta : FROM_BEST) {
            long price = shifted(touch, sign * delta);
            best = atPrice(m, inventory, sign, price, resting, leaves, ahead, best);
        }
        return best;
    }

    private Choice atPrice(Market m, long inventory, int sign, long price, long resting, long leaves,
                           long ahead, Choice best) {
        if (price <= 0 || (sign > 0 ? price >= m.ask() : price <= m.bid())) return best;
        long touch = sign > 0 ? m.bid() : m.ask();
        long depth = sign > 0 ? m.bidDepth() : m.askDepth();
        double distance = sign * (double) (touch - price);
        long otherAtTouch = Math.max(0, depth - (resting == touch ? leaves : 0));
        double newAhead = distance < 0 ? 0 : otherAtTouch * (1 + distance);
        if (price == resting) newAhead = Math.max(newAhead, ahead);
        double fairEdge = sign * ((m.midpointFloor() - price) + Signals.fraction(m) + fairShift);
        double adverse = enabled("toxicity") ? regime * (sign > 0 ? bidAdverse : askAdverse) : 0;
        double edge = fairEdge - adverse - (enabled("fee") ? fee : 0);
        double mean = sign > 0 ? meanSells : meanBuys;
        double frequency = sign > 0 ? sellFrequency : buyFrequency;
        double tail = 1 - 1 / Math.max(1.01, mean);
        for (int size = enabled("size") ? 1 : MAX_SIZE; size <= MAX_SIZE; size++) {
            if (price > Long.MAX_VALUE / size) continue;
            boolean keep = enabled("queue") && resting == price && leaves == size;
            double queue = keep ? ahead : newAhead;
            double first = enabled("fill") ? frequency * Math.pow(tail, queue) : 0.5;
            double value = 0, probability = first;
            for (int k = 1; k <= size; k++) {
                // Incremental quadratic cost if this lot is reached after the preceding k-1.
                double penalty = enabled("inventory") ? 0.07 * regime * (sign * (double) inventory + k - 0.5) : 0;
                value += probability * (edge - penalty);
                if (enabled("fill")) probability *= tail;
            }
            if (value > best.value || (keep && value > 0 && value == best.value))
                best = new Choice(price, size, value);
        }
        return best;
    }

    private static long shifted(long price, int ticks) {
        if (ticks > 0 && price > Long.MAX_VALUE - ticks) return 0;
        return price + ticks;
    }

    private static double clamp(double x, double min, double max) { return Math.max(min, Math.min(max, x)); }
}
