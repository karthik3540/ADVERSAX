package com.adversax.strategy;

import com.adversax.domain.Side;
import com.adversax.tournament.QuotePolicy;
import java.util.ArrayDeque;
import java.util.Objects;

/** Optional size cap around the selected v2-no-spread policy. */
public final class ThinGuard implements QuotePolicy {
    private record Execution(long step, Side side, long price, long quantity) {}
    private final ArrayDeque<Execution> pending = new ArrayDeque<>();
    private final EdgePolicy base;
    private final int cap;
    private Market previous;
    private long latestStep = -1, latestFill = -1;
    private double buyMarkout, sellMarkout, movement, pressure;
    private long buyObservations, sellObservations;

    public ThinGuard(int fee, int cap) {
        if (cap != 1 && cap != 2) throw new IllegalArgumentException("guard cap must be one or two lots");
        this.cap = cap;
        base = new EdgePolicy("v2-no-spread", fee);
    }

    @Override
    public void onFill(long step, Side side, long price, long quantity) {
        if (step < 0 || step < latestFill || step < latestStep || price <= 0 || quantity <= 0)
            throw new IllegalArgumentException("invalid or delayed venue fill");
        pending.addLast(new Execution(step, Objects.requireNonNull(side), price, quantity));
        latestFill = step;
    }

    @Override
    public Quotes quote(Market m, long inventory, long bid, long bidLeaves, long ask, long askLeaves,
                        long bidAhead, long askAhead) {
        Quotes q = base.quote(m, inventory, bid, bidLeaves, ask, askLeaves, bidAhead, askAhead);
        if (m.step() <= latestStep) return q;
        latestStep = m.step();
        if (!m.usable() || bidAhead < 0 || askAhead < 0 || !EdgePolicy.validResting(bid, bidLeaves)
                || !EdgePolicy.validResting(ask, askLeaves)) return q;
        mature(m);
        if (previous != null) {
            double change = Math.abs((m.midpointFloor() - previous.midpointFloor())
                    + Signals.fraction(m) - Signals.fraction(previous));
            movement += 0.3 * (Math.min(20, change / (m.step() - previous.step())) - movement);
        }
        previous = m;
        long bidDepth = Math.max(0, m.bidDepth() - (bid == m.bid() ? bidLeaves : 0));
        long askDepth = Math.max(0, m.askDepth() - (ask == m.ask() ? askLeaves : 0));
        double combined = (double) bidDepth + askDepth;
        pressure += 0.4 * (Math.tanh(m.signedVolume() / Math.max(1, combined / 2)) - pressure);
        if (movement < 1.2 || combined > 14 || Math.min(bidDepth, askDepth) > 4) return q;
        long bidSize = q.bidSize(), askSize = q.askSize();
        if (buyObservations >= 2 && buyMarkout < -0.4 && (pressure < -0.1 || inventory > 0))
            bidSize = Math.min(bidSize, cap);
        if (sellObservations >= 2 && sellMarkout < -0.4 && (pressure > 0.1 || inventory < 0))
            askSize = Math.min(askSize, cap);
        return new Quotes(q.bid(), q.ask(), bidSize, askSize);
    }

    private void mature(Market m) {
        double buySum = 0, buyLots = 0, sellSum = 0, sellLots = 0;
        while (!pending.isEmpty() && pending.peekFirst().step() < m.step()) {
            Execution execution = pending.removeFirst();
            double edge = (m.midpointFloor() - execution.price()) + Signals.fraction(m);
            if (execution.side() == Side.BUY) {
                buySum += execution.quantity() * edge;
                buyLots += execution.quantity();
            } else {
                sellSum -= execution.quantity() * edge;
                sellLots += execution.quantity();
            }
        }
        if (buyLots > 0) {
            double mean = buySum / buyLots;
            buyMarkout = buyObservations++ == 0 ? mean : buyMarkout + 0.3 * (mean - buyMarkout);
        }
        if (sellLots > 0) {
            double mean = sellSum / sellLots;
            sellMarkout = sellObservations++ == 0 ? mean : sellMarkout + 0.3 * (mean - sellMarkout);
        }
    }
}
