package com.adversax.benchmark;

import com.adversax.simulation.Config;
import com.adversax.simulation.Result;
import com.adversax.simulation.Simulation;

import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/** Offline paired synthetic-market evaluation with a frozen, disjoint three-way seed split. */
public final class Evaluation {
    private static final List<String> MODELS = List.of("fixed", "inventory", "as", "adaptive");
    private static final List<String> ABLATIONS = List.of("no-toxicity", "no-volatility", "no-inventory");
    private static final List<String> SCENARIOS = List.of("normal", "toxic", "thin", "competitive", "shock", "latency");
    private static final int STEPS = 500;
    private static final int HELDOUT_SEEDS = 12;

    private record Candidate(String strategy, int spread) {}
    private record Trial(int seed, Result result) {}
    private record Score(double utility, double filledLotsPerStep, double quotedFraction) {
        boolean eligible() { return filledLotsPerStep >= 0.02 && quotedFraction >= 0.25; }
    }

    private Evaluation() {}

    public static void main(String[] args) throws IOException {
        if (args.length > 1) throw new IllegalArgumentException("Usage: Evaluation [output-directory]");
        Path directory = Path.of(args.length == 0 ? "reports" : args[0]);
        Files.createDirectories(directory);
        Map<String, Candidate> finalists = new LinkedHashMap<>();
        Candidate winner = null;
        double best = Double.NEGATIVE_INFINITY;
        try (var raw = writer(directory, "trials.csv"); var scoring = writer(directory, "selection.csv")) {
            raw.println("split,strategy,half_spread,seed,scenario,steps,net_pnl,liquidation_pnl,drawdown,peak_inventory,filled_lots,submitted_lots,quoted_steps,signed_markout,markout_lots,fees,spread_capture");
            scoring.println("split,strategy,half_spread,mean_utility,filled_lots_per_step,quoted_fraction,eligible");
            for (String model : MODELS) {
                Map<Candidate, Score> development = new LinkedHashMap<>();
                for (int spread : List.of(1, 2, 3)) {
                    Candidate c = new Candidate(model, spread);
                    var rows = run(c, "development", 101, 4, SCENARIOS.subList(0, 4), raw);
                    development.put(c, score(c, "development", rows, scoring));
                }
                var shortlist = development.keySet().stream()
                        .sorted((a, b) -> compare(development.get(b), development.get(a))).limit(2).toList();
                Candidate selected = null;
                Score selectedScore = null;
                for (Candidate c : shortlist) {
                    Score validation = score(c, "validation", run(c, "validation", 201, 6, SCENARIOS, raw), scoring);
                    if (selected == null || compare(validation, selectedScore) > 0) {
                        selected = c;
                        selectedScore = validation;
                    }
                }
                finalists.put(model, selected);
                if (selectedScore.eligible() && selectedScore.utility() > best) {
                    best = selectedScore.utility();
                    winner = selected;
                }
            }
            Map<Candidate, List<Trial>> results = new LinkedHashMap<>();
            for (Candidate c : finalists.values())
                results.put(c, run(c, "heldout", 1001, HELDOUT_SEEDS, SCENARIOS, raw));
            for (String name : ABLATIONS) {
                var c = new Candidate(name, finalists.get("adaptive").spread());
                results.put(c, run(c, "heldout", 1001, HELDOUT_SEEDS, SCENARIOS, raw));
            }
            summarize(directory, finalists, results);
            if (raw.checkError() || scoring.checkError()) throw new IOException("Could not write experiment output");
        }

        var selection = winner == null ? "none" : winner.strategy() + "," + winner.spread();
        Files.writeString(directory.resolve("validation-winner.txt"), selection + System.lineSeparator());
        // Profile a fixed model to keep environment comparisons independent of model selection.
        profile(directory);
        System.out.println("Validation selection = " + selection + ". Reports written to " + directory);
    }

    private static int compare(Score first, Score second) {
        int eligibility = Boolean.compare(first.eligible(), second.eligible());
        return eligibility != 0 ? eligibility : Double.compare(first.utility(), second.utility());
    }

    private static PrintWriter writer(Path directory, String name) throws IOException {
        return new PrintWriter(Files.newBufferedWriter(directory.resolve(name)));
    }

    private static List<Trial> run(Candidate c, String split, int firstSeed, int seeds,
                                   List<String> scenarios, PrintWriter raw) {
        List<Trial> rows = new ArrayList<>();
        for (int seed = firstSeed; seed < firstSeed + seeds; seed++) {
            for (String scenario : scenarios) {
                Result r = Simulation.run(Config.sample().withRun(seed, STEPS, scenario, c.strategy(), c.spread()));
                rows.add(new Trial(seed, r));
                raw.printf(Locale.ROOT, "%s,%s,%d,%d,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",
                        split, c.strategy(), c.spread(), seed, scenario, STEPS, r.pnl(), r.liquidationPnl(),
                        r.drawdown(), r.peakInventory(), r.filledLots(), r.submittedLots(), r.quotedSteps(),
                        r.signedMarkout(), r.markoutLots(), r.fees(), r.spreadCapture());
            }
        }
        return rows;
    }

    private static Score score(Candidate c, String split, List<Trial> rows, PrintWriter scoring) {
        double utility = 0, lots = 0, quoting = 0;
        for (Trial t : rows) {
            Result r = t.result();
            utility += r.liquidationPnl() - 0.25 * r.drawdown();
            lots += r.filledLots();
            quoting += r.quotedSteps();
        }
        double decisions = (double) rows.size() * STEPS;
        Score value = new Score(utility / rows.size(), lots / decisions, quoting / decisions);
        scoring.printf(Locale.ROOT, "%s,%s,%d,%.8f,%.8f,%.8f,%b%n", split, c.strategy(), c.spread(),
                value.utility(), value.filledLotsPerStep(), value.quotedFraction(), value.eligible());
        return value;
    }

    private static void summarize(Path directory, Map<String, Candidate> finalists,
                                  Map<Candidate, List<Trial>> results) throws IOException {
        try (var out = writer(directory, "heldout.csv")) {
            out.println("strategy,half_spread,reference,seed_count,mean_liquidation_pnl,worst_liquidation_pnl,mean_drawdown,peak_abs_inventory,filled_lots_per_step,fill_fraction,quoted_fraction,paired_mean_liquidation_delta,delta_ci95_low,delta_ci95_high");
            for (var entry : results.entrySet()) {
                Candidate c = entry.getKey();
                Candidate reference = finalists.get(ABLATIONS.contains(c.strategy()) ? "adaptive" : "fixed");
                List<Trial> paired = results.get(reference);
                double[] deltas = new double[HELDOUT_SEEDS];
                double pnl = 0, drawdown = 0, filled = 0, quoted = 0, submitted = 0;
                long peak = 0, worst = Long.MAX_VALUE;
                var rows = entry.getValue();
                for (int i = 0; i < rows.size(); i++) {
                    Trial t = rows.get(i);
                    Result r = t.result();
                    long value = r.liquidationPnl();
                    deltas[t.seed() - 1001] += ((double) value - paired.get(i).result().liquidationPnl()) / SCENARIOS.size();
                    pnl += value;
                    drawdown += r.drawdown();
                    filled += r.filledLots();
                    submitted += r.submittedLots();
                    quoted += r.quotedSteps();
                    worst = Math.min(worst, value);
                    peak = Math.max(peak, r.peakInventory());
                }
                double delta = Arrays.stream(deltas).average().orElseThrow();
                double sumSquares = Arrays.stream(deltas).map(x -> (x - delta) * (x - delta)).sum();
                // Two-sided Student-t critical value for 11 df, with one paired observation per seed.
                double radius = 2.200985 * Math.sqrt(sumSquares / (HELDOUT_SEEDS * (HELDOUT_SEEDS - 1)));
                int n = rows.size();
                out.printf(Locale.ROOT,"%s,%d,%s,%d,%.8f,%d,%.8f,%d,%.8f,%.8f,%.8f,%.8f,%.8f,%.8f%n",
                        c.strategy(), c.spread(), reference.strategy(), HELDOUT_SEEDS, pnl/n, worst, drawdown/n, peak,
                        filled/(n*STEPS), submitted == 0 ? 0 : filled/submitted, quoted/(n*STEPS), delta,
                        delta-radius, delta+radius);
            }
            if (out.checkError()) throw new IOException("Could not write held-out summary");
        }
    }

    private static void profile(Path directory) throws IOException {
        var runtime = ManagementFactory.getRuntimeMXBean();
        var os = ManagementFactory.getOperatingSystemMXBean();
        var heap = ManagementFactory.getMemoryMXBean();
        var environment = new Properties();
        environment.setProperty("jvm", System.getProperty("java.vm.name") + " " + System.getProperty("java.runtime.version"));
        environment.setProperty("options", String.join(" ",runtime.getInputArguments()));
        environment.setProperty("os", os.getName() + " " + os.getVersion() + " " + os.getArch());
        environment.setProperty("cpu", System.getenv().getOrDefault("PROCESSOR_IDENTIFIER", "unreported"));
        environment.setProperty("processors", String.valueOf(os.getAvailableProcessors()));
        environment.setProperty("max_heap_bytes", String.valueOf(Runtime.getRuntime().maxMemory()));
        environment.setProperty("sample_config", Config.sample().toString());
        try (var output = Files.newBufferedWriter(directory.resolve("environment.properties"))) {
            environment.store(output, "Observed evaluation host");
        }
        try (var timing = writer(directory, "timing.csv")) {
            timing.println("steps,seed,elapsed_ns,steps_per_second,decision_samples,p50_decision_ns,p95_decision_ns,p99_decision_ns,heap_before_bytes,heap_after_bytes,gc_count,gc_ms");
            for (int steps : List.of(1000, 10000)) {
                for (int i = 0; i < 3; i++)
                    Simulation.run(Config.sample().withRun(800+i, steps, "normal", "adaptive", 2), ignored -> {});
                for (int i = 0; i < 7; i++) {
                    var config = Config.sample().withRun(900+i, steps, "normal", "adaptive", 2);
                    long[] samples = new long[steps];
                    int[] count = {0};
                    long gcBefore = gc(true), msBefore = gc(false), usedBefore = heap.getHeapMemoryUsage().getUsed();
                    long start = System.nanoTime();
                    Simulation.run(config, ns -> samples[count[0]++] = ns);
                    long elapsed = System.nanoTime() - start;
                    long usedAfter = heap.getHeapMemoryUsage().getUsed(), collections = gc(true)-gcBefore;
                    long gcMillis = gc(false)-msBefore;
                    Arrays.sort(samples, 0, count[0]);
                    timing.printf(Locale.ROOT,"%d,%d,%d,%.4f,%d,%d,%d,%d,%d,%d,%d,%d%n", steps, 900+i,
                            elapsed, steps*1e9/elapsed, count[0], percentile(samples,count[0],.5),
                            percentile(samples,count[0],.95), percentile(samples,count[0],.99),
                            usedBefore,usedAfter,collections,gcMillis);
                }
            }
            if (timing.checkError()) throw new IOException("Could not write timing samples");
        }
    }

    private static long percentile(long[] values, int count, double p) {
        return count == 0 ? 0 : values[(int) Math.ceil(count * p) - 1];
    }

    private static long gc(boolean counts) {
        return ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(b -> counts ? b.getCollectionCount() : b.getCollectionTime()).filter(x -> x >= 0).sum();
    }
}
