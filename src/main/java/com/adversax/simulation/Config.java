package com.adversax.simulation;

import java.util.Set;

/** Bound each run so all supported paths fit the fixed-point ledger. */
public record Config(long seed, int steps, String scenario, String strategy, int halfSpread,
                     int size, int limit, long cash, int fee, int latency, long stopLoss, int sweepTicks) {
    public Config(long seed, int steps, String scenario, String strategy, int halfSpread,
                  int size, int limit, long cash, int fee, int latency, long stopLoss) {
        this(seed, steps, scenario, strategy, halfSpread, size, limit, cash, fee, latency, stopLoss, 100);
    }
    public Config {
        if (!Set.of("normal","toxic","shock","thin","latency","competitive").contains(scenario))
            throw new IllegalArgumentException("unknown scenario " + scenario);
        if (steps < 1 || steps > 1_000_000 || halfSpread < 1 || halfSpread > 500
                || size < 1 || size > 100 || limit < 1 || limit > 10_000
                || cash < 1 || cash > 1_000_000_000_000L || fee < 0 || fee > 100
                || latency < 0 || latency > 100 || stopLoss < 1 || sweepTicks < 1 || sweepTicks > 500)
            throw new IllegalArgumentException("configuration outside supported range");
    }
    public static Config sample() {
        return new Config(42, 2000, "normal", "fixed", 2, 4, 30, 1_000_000, 0, 0, 10_000);
    }
    public Config withRun(long seed, int steps, String scenario, String strategy, int halfSpread) {
        return new Config(seed, steps, scenario, strategy, halfSpread, size, limit, cash, fee, latency, stopLoss, sweepTicks);
    }
}
