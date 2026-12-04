package com.adversax.strategy;

/** Zero quantity withdraws that side. */
public record Quotes(long bid, long ask, long bidSize, long askSize) {
    static final Quotes EMPTY = new Quotes(0, 0, 0, 0);

    static Quotes passive(long bid, long ask, long bidSize, long askSize, Market market) {
        long buy = Math.min(bid, market.ask() - 1);
        long sell = Math.max(ask, market.bid() + 1);
        long buys = buy > 0 && bidSize <= Long.MAX_VALUE / buy ? bidSize : 0;
        long sells = ask > 0 && askSize <= Long.MAX_VALUE / sell ? askSize : 0;
        if (buys > 0 && sells > 0 && buy >= sell) return EMPTY;
        return new Quotes(buys > 0 ? buy : 0, sells > 0 ? sell : 0, buys, sells);
    }
}
