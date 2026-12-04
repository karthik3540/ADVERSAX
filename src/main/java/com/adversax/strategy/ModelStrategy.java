package com.adversax.strategy;

final class ModelStrategy implements Strategy {
    enum Model { INVENTORY, VOLATILITY, AS, FLOW, ADAPTIVE, NO_TOXICITY, NO_VOLATILITY, NO_INVENTORY }

    private final Model model;
    private final long halfSpread;
    private final long size;
    private final long horizon;
    private final long fee;
    private final Signals signals = new Signals();
    private long lastStep = -1;

    ModelStrategy(Model model, long halfSpread, long size, long horizon, long fee) {
        this.model = model;
        this.halfSpread = halfSpread;
        this.size = size;
        this.horizon = horizon;
        this.fee = fee;
    }

    @Override
    public Quotes quote(Market market, long inventory) {
        if (market.step() <= lastStep) return Quotes.EMPTY;
        lastStep = market.step();
        if (!market.usable()) return Quotes.EMPTY;
        signals.observe(market);
        double center = 0;
        double width = halfSpread;
        double bidExtra = 0, askExtra = 0;
        long bidSize = size, askSize = size;
        double scale = halfSpread;
        double inventoryShift = clamp((double) inventory / size / 4, -2, 2) * scale;
        switch (model) {
            case INVENTORY -> center -= inventoryShift;
            case VOLATILITY -> width += Math.sqrt(signals.variance());
            case AS -> {
                double gamma = 0.05;
                double k = 1.0 / scale;
                long remainingSteps = Math.min(20, Math.max(0, horizon - market.step()));
                double inventoryRisk = gamma * signals.variance() * remainingSteps;
                center = -inventory * inventoryRisk;
                width = 0.5 * inventoryRisk + Math.log1p(gamma / k) / gamma;
            }
            case FLOW -> center = fairValueShift(market);
            default -> {
                center = fairValueShift(market);
                if (model != Model.NO_INVENTORY) {
                    center -= inventoryShift;
                    if (inventory > 0) bidSize = reducedSize((double) inventory / size / 8);
                    if (inventory < 0) askSize = reducedSize(-(double) inventory / size / 8);
                }
                if (model != Model.NO_VOLATILITY) width += 0.25 * Math.sqrt(signals.variance());
                width += fee;
                if (model != Model.NO_TOXICITY) {
                    double pressure = signals.pressure();
                    askExtra = Math.max(0, pressure) * 3 * scale;
                    bidExtra = Math.max(0, -pressure) * 3 * scale;
                    if (pressure > 0.25) askSize = Math.min(askSize, reducedSize(pressure));
                    if (pressure < -0.25) bidSize = Math.min(bidSize, reducedSize(-pressure));
                }
            }
        }
        double halfTick = Signals.fraction(market);
        long bid = addOffset(market.midpointFloor(), Math.floor(halfTick + center - width - bidExtra));
        long ask = addOffset(market.midpointFloor(), Math.ceil(halfTick + center + width + askExtra));
        return Quotes.passive(bid, ask, bidSize, askSize, market);
    }

    private double fairValueShift(Market market) {
        return clamp(0.5 * signals.micropriceOffset(market) + signals.flow() * halfSpread,
                -2.0 * halfSpread, 2.0 * halfSpread);
    }

    private long reducedSize(double severity) {
        return Math.max(1, (long) Math.floor(size * (1 - clamp(severity, 0, 0.75))));
    }

    private static long addOffset(long price, double offset) {
        if (!Double.isFinite(offset) || offset >= 0x1.0p63 || offset < -0x1.0p63) return 0;
        long ticks = (long) offset;
        if (ticks > Long.MAX_VALUE - price) return 0;
        return price + ticks;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
