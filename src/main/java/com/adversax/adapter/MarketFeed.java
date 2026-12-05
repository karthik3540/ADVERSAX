package com.adversax.adapter;

import com.adversax.domain.Side;
import com.adversax.strategy.Market;

import java.util.Optional;

/** Single-writer top-of-book feed. Clock units are logical steps and sequence numbers start at zero or above. */
public final class MarketFeed {
    private final long maxAge;
    private long lastClock = -1;
    private long acceptedSequence = -1;
    private long acceptedStep = -1;
    private long recoveryFloor = -1;
    private Market market;

    public MarketFeed(long maxAge) {
        if (maxAge < 0) throw new IllegalArgumentException("negative maximum feed age");
        this.maxAge = maxAge;
    }

    /** A snapshot replaces both sides and may skip any number of incremental events. */
    public Optional<Market> snapshot(long sequence, Market quote, long now) {
        if (quote == null || !observeClock(now) || !timely(quote.step(), now)
                || sequence <= acceptedSequence || sequence < recoveryFloor
                || !usable(quote)) return disconnect();
        return accept(sequence, quote);
    }

    /** A delta replaces the full price/depth pair on one side; volume describes this observation. */
    public Optional<Market> update(long sequence, long step, Side side, long price, long depth,
                                   long signedVolume, long now) {
        if (!observeClock(now) || !timely(step, now) || sequence < 0 || side == null
                || price <= 0 || depth <= 0) return disconnect();
        if (market == null || acceptedSequence == Long.MAX_VALUE || sequence != acceptedSequence + 1) {
            recoveryFloor = Math.max(recoveryFloor, sequence);
            return disconnect();
        }
        Market next = side == Side.BUY
                ? new Market(step, price, market.ask(), depth, market.askDepth(), signedVolume)
                : new Market(step, market.bid(), price, market.bidDepth(), depth, signedVolume);
        if (!usable(next)) return disconnect();
        return accept(sequence, next);
    }

    /** Reading a stale book invalidates it until a fresh snapshot arrives. */
    public Optional<Market> current(long now) {
        if (!observeClock(now) || market == null || !timely(market.step(), now)) return disconnect();
        return Optional.of(market);
    }

    public Optional<Market> disconnect() {
        market = null;
        return Optional.empty();
    }

    private boolean observeClock(long now) {
        if (now < 0 || now < lastClock) return false;
        lastClock = now;
        return true;
    }

    private boolean timely(long step, long now) {
        return step >= 0 && step >= acceptedStep && step <= now && now - step <= maxAge;
    }

    private static boolean usable(Market quote) {
        return quote.bid() > 0 && quote.ask() > quote.bid()
                && quote.bidDepth() > 0 && quote.askDepth() > 0;
    }

    private Optional<Market> accept(long sequence, Market next) {
        acceptedSequence = sequence;
        acceptedStep = next.step();
        recoveryFloor = sequence;
        market = next;
        return Optional.of(next);
    }
}
