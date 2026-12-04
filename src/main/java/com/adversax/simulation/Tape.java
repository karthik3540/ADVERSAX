package com.adversax.simulation;

import java.util.SplittableRandom;

/** Exogenous path uses a private RNG. Strategy choices never change the sequence. */
final class Tape {
    record Interval(int bidWidth, int askWidth, int bidDepth, int askDepth, int signedSize,
                    int move, boolean connected, int competitorWidth) {}
    private final SplittableRandom rng;
    private final String scenario;
    private final int rivalWidth;
    private int direction = 1;

    Tape(Config config) {
        rng = new SplittableRandom(config.seed());
        scenario = config.scenario();
        rivalWidth = rng.nextInt(1, 5);
    }

    Interval next(int step) {
        boolean toxic = scenario.equals("toxic") || (step / 80) % 5 == 3;
        if (rng.nextDouble() > (toxic ? .90 : .52)) direction = -direction;
        int noise = rng.nextInt(-1, 2);
        int move = noise + (toxic && rng.nextDouble() < .80 ? direction * 3 : 0);
        if (scenario.equals("shock") && step % 120 == 60)
            move += step % 240 == 60 ? -55 : 55;
        int depth = scenario.equals("thin") ? 2 : 8;
        int bidWidth = rng.nextInt(2, 6);
        int askWidth = rng.nextInt(2, 6);
        return new Interval(bidWidth, askWidth, rng.nextInt(1, depth+1), rng.nextInt(1, depth+1),
                direction * rng.nextInt(1, 12), move, !scenario.equals("thin") || step % 53 > 2,
                scenario.equals("competitive") ? rivalWidth : 0);
    }
}
