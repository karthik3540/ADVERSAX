package com.adversax.strategy;

/** Constant-space features from completed top-of-book observations. */
final class Signals {
    private Market previous;
    private double variance = 0.25;
    private double flow;
    private double trade;
    private double imbalance;

    void observe(Market market) {
        double depth = (double) market.bidDepth() + market.askDepth();
        imbalance = (market.bidDepth() - market.askDepth()) / depth;
        trade = 0.5 * trade + 0.5 * Math.tanh(2.0 * market.signedVolume() / depth);
        if (previous != null) {
            long elapsed = market.step() - previous.step();
            double change = (market.midpointFloor() - previous.midpointFloor())
                    + fraction(market) - fraction(previous);
            double weight = -Math.expm1(elapsed * Math.log(0.9));
            variance += weight * (change * change / elapsed - variance);
            double bidChange = demandChange(previous.bid(), previous.bidDepth(), market.bid(), market.bidDepth());
            double askChange = demandChange(-previous.ask(), previous.askDepth(), -market.ask(), market.askDepth());
            flow = 0.5 * flow + 0.5 * Math.tanh((bidChange - askChange) / depth);
        }
        previous = market;
    }

    private static double demandChange(long oldPrice, long oldDepth, long price, long depth) {
        if (price == oldPrice) return depth - oldDepth;
        return price > oldPrice ? depth : -oldDepth;
    }

    static double fraction(Market market) {
        return ((market.ask() - market.bid()) & 1) * 0.5;
    }

    double variance() { return variance; }

    double micropriceOffset(Market market) { return imbalance * (0.5 * (market.ask() - market.bid())); }

    double pressure() { return 0.5 * trade + 0.35 * flow + 0.15 * imbalance; }

    double flow() { return flow; }
}
