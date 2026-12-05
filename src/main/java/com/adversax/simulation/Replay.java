package com.adversax.simulation;

import java.io.IOException;
import java.nio.file.Path;

/** CLI for replaying a complete external interval tape through the normal venue. */
public final class Replay {
    private Replay() {}

    public static void main(String[] args) throws IOException {
        if (args.length == 0 || args.length > 5) {
            throw new IllegalArgumentException("usage: Replay path.csv [strategy [halfSpread [scenario [seed]]]]");
        }
        CsvTape tape = CsvTape.load(Path.of(args[0]));
        Config d = Config.sample();
        String strategy = args.length > 1 ? args[1] : d.strategy();
        int halfSpread = args.length > 2 ? Integer.parseInt(args[2]) : d.halfSpread();
        String scenario = args.length > 3 ? args[3] : d.scenario();
        long seed = args.length > 4 ? Long.parseLong(args[4]) : d.seed();
        Config config = d.withRun(seed, tape.steps(), scenario, strategy, halfSpread);
        Result result = Simulation.replay(config, tape::at);
        System.out.println("seed,steps,scenario,strategy," + Result.header());
        System.out.println(seed + "," + tape.steps() + "," + scenario + "," + strategy + "," + result.csv());
    }
}
