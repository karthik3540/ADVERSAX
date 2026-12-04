package com.adversax.strategy;

/** Previous signed volume counts buyer-initiated lots positively. */
public record Market(long step, long bid, long ask, long bidDepth, long askDepth, long signedVolume) {
    boolean usable() {
        return step >= 0 && bid > 0 && ask > bid && bidDepth > 0 && askDepth > 0;
    }

    long midpointFloor() {
        return bid + (ask - bid) / 2;
    }
}
