package com.adversax.strategy;

public final class Strategies {
    private Strategies() {}

    public static Strategy create(String name, long halfSpread, long size, long horizon) {
        return create(name, halfSpread, size, horizon, 0);
    }

    public static Strategy create(String name, long halfSpread, long size, long horizon, long feePerLot) {
        if (halfSpread <= 0 || size <= 0 || horizon <= 0 || feePerLot < 0)
            throw new IllegalArgumentException("positive spread, size and horizon and nonnegative fee required");
        if (!"fixed".equals(name)) {
            ModelStrategy.Model model = switch (name) {
                case "inventory" -> ModelStrategy.Model.INVENTORY;
                case "volatility" -> ModelStrategy.Model.VOLATILITY;
                case "as" -> ModelStrategy.Model.AS;
                case "flow" -> ModelStrategy.Model.FLOW;
                case "adaptive" -> ModelStrategy.Model.ADAPTIVE;
                case "no-toxicity" -> ModelStrategy.Model.NO_TOXICITY;
                case "no-volatility" -> ModelStrategy.Model.NO_VOLATILITY;
                case "no-inventory" -> ModelStrategy.Model.NO_INVENTORY;
                default -> throw new IllegalArgumentException("unknown strategy: " + name);
            };
            return new ModelStrategy(model, halfSpread, size, horizon, feePerLot);
        }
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
