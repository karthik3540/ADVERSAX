package com.adversax.strategy;

public final class Strategies {
    private Strategies() {}

    public static Strategy create(String name, long halfSpread, long size, long horizon) {
        if (halfSpread <= 0 || size <= 0 || horizon <= 0)
            throw new IllegalArgumentException("positive half-spread, size and horizon required");
        if (!"fixed".equals(name)) throw new IllegalArgumentException("unknown strategy: " + name);
        return new Strategy() {
            private long previousStep = -1;

            @Override
            public Quotes quote(Market market, long inventory) {
                if (market.step() <= previousStep) return Quotes.EMPTY;
                previousStep = market.step();
                if (!market.usable()) return Quotes.EMPTY;
                long floor = market.midpointFloor();
                long ceil = floor + ((market.ask() - market.bid()) & 1);
                long ask = halfSpread > Long.MAX_VALUE - ceil ? 0 : ceil + halfSpread;
                return Quotes.passive(floor - halfSpread, ask, size, size, market);
            }
        };
    }
}
