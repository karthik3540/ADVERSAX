package com.adversax.benchmark;

import com.adversax.tournament.Rules;
import com.adversax.tournament.Tournament;
import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.SplittableRandom;

/** Preregistered focal replacement runs. Each paired estimate uses equally weighted worlds. */
public final class GuardStudy {
    private static final String BASE = "v2-no-spread", MILD = "thin-guard-mild", FIRM = "thin-guard";
    private static final String[] FAMILIES = {"ordinary", "thin-informed"};
    private static final int[] N = {12, 16, 32};
    private static final String[] SPLITS = {"development", "validation", "confirmation"};
    private static final int STEPS = 300, SEATS = 4;
    private record World(Rules rules, List<String> peers) {}
    private record Score(double net, double filled, long violations, long maxDrawdown) {}
    private record Summary(double delta, double lo, double hi, double tailDelta, double fillRatio,
                           double active, long violations, long maxDrawdown, long baseMaxDrawdown) {
        boolean participation(int family) {
            return violations == 0 && fillRatio >= (family == 0 ? 0.8 : 0.55);
        }
        boolean pass(int family) {
            if (!participation(family) || active < 0.90) return false;
            return family == 0 ? delta >= -25 && lo >= -60
                    : delta > 0 && lo > 0 && tailDelta > 0 && maxDrawdown <= 1.05 * baseMaxDrawdown;
        }
    }

    private GuardStudy() {}

    static World world(int split, int family, int i) {
        int seed = 7_310_000 + split * 10_000 + family * 200 + i;
        SplittableRandom r = new SplittableRandom(seed ^ 0x34921bd687f51a2cL);
        boolean thin = family == 1;
        Rules rules = new Rules(seed, STEPS, r.nextInt(2), r.nextInt(3), thin ? r.nextInt(1, 4) : r.nextInt(3),
                thin ? r.nextInt(1, 4) : r.nextInt(5, 13), thin ? r.nextInt(2, 7) : r.nextInt(3, 8),
                thin ? r.nextInt(3, 8) : r.nextInt(1, 4), thin ? r.nextInt(58, 90) : r.nextInt(10, 43));
        List<String> peers = new ArrayList<>(List.of("fixed","inventory","as","flow","volatility","adaptive",BASE));
        Collections.shuffle(peers, new Random(r.nextLong()));
        return new World(rules, List.copyOf(peers.subList(0, SEATS - 1)));
    }

    private static Score collect(World w, String model, int split, int family, int i, Writer rows) throws IOException {
        double net = 0, filled = 0;
        long violations = 0, worst = 0;
        List<String> roster = new ArrayList<>(w.peers());
        roster.add(0, model);
        for (int seat = 0; seat < SEATS; seat++) {
            if (seat > 0) Collections.rotate(roster, 1);
            var x = Tournament.run(w.rules(), roster).get(seat);
            net += x.net();
            filled += x.filled();
            violations += x.violations();
            worst = Math.max(worst, x.drawdown());
            Rules r = w.rules();
            rows.write(String.join(",", SPLITS[split], FAMILIES[family], ""+i, ""+r.seed(), model, ""+seat,
                    String.join("|",roster), ""+r.fee(), ""+r.submitDelay(), ""+r.cancelDelay(), ""+r.depth(),
                    ""+r.sweep(), ""+r.volatility(), ""+r.informedPct(), ""+x.net(), ""+x.filled(), ""+x.drawdown(),
                    ""+x.peakInventory(), ""+x.adverseCost(), ""+x.violations()) + "\n");
        }
        return new Score(net / SEATS, filled / SEATS, violations, worst);
    }

    private static double tail(double[] scores) {
        return Arrays.stream(scores).sorted().limit((scores.length + 4)/5).average().orElseThrow();
    }

    private static Summary summarize(List<Score> base, List<Score> candidate) {
        int n = base.size();
        double[] b = new double[n], c = new double[n], d = new double[n];
        long violations = 0, worst = 0, bworst = 0;
        double baseLots = 0, lots = 0;
        int active = 0;
        for (int i = 0; i < n; i++) {
            Score x = base.get(i), y = candidate.get(i);
            b[i] = x.net(); c[i] = y.net(); d[i] = c[i] - b[i];
            baseLots += x.filled(); lots += y.filled();
            if (y.filled() > 0) active++;
            violations += y.violations();
            worst = Math.max(worst, y.maxDrawdown()); bworst = Math.max(bworst, x.maxDrawdown());
        }
        SplittableRandom bootstrap = new SplittableRandom(8319);
        double[] replicates = new double[2000];
        for (int j = 0; j < replicates.length; j++) {
            for (int i = 0; i < n; i++) replicates[j] += d[bootstrap.nextInt(n)] / n;
        }
        Arrays.sort(replicates);
        return new Summary(Arrays.stream(d).average().orElseThrow(), replicates[49], replicates[1949],
                tail(c) - tail(b), baseLots == 0 ? 0 : lots / baseLots, (double) active/n, violations, worst, bworst);
    }

    private static Summary[][] run(Path out, int split, List<String> candidates) throws IOException {
        Summary[][] results = new Summary[candidates.size()][2];
        try (Writer rows = Files.newBufferedWriter(out.resolve(SPLITS[split]+"-trials.csv"));
             Writer stats = Files.newBufferedWriter(out.resolve(SPLITS[split]+"-summary.csv"))) {
            rows.write("split,family,world,seed,model,focalSeat,roster,fee,submit,cancel,depth,sweep,volatility,informedPct,net,filled,drawdown,peakInventory,adverseCost,violations\n");
            stats.write("family,model,worlds,deltaNet,lower95,upper95,lower20Delta,fillRatio,activeFraction,violations,maxDrawdown,baseMaxDrawdown,pass\n");
            for (int f = 0; f < 2; f++) {
                List<Score> base = new ArrayList<>();
                List<List<Score>> measured = new ArrayList<>();
                for (int k = 0; k < candidates.size(); k++) measured.add(new ArrayList<>());
                for (int i = 0; i < N[split]; i++) {
                    World world = world(split, f, i);
                    base.add(collect(world,BASE,split,f,i,rows));
                    for (int k = 0; k < candidates.size(); k++)
                        measured.get(k).add(collect(world,candidates.get(k),split,f,i,rows));
                }
                for (int k = 0; k < candidates.size(); k++) {
                    Summary s = summarize(base, measured.get(k));
                    results[k][f] = s;
                    stats.write(String.format(Locale.ROOT,"%s,%s,%d,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%d,%d,%d,%s%n",
                            FAMILIES[f], candidates.get(k), N[split], s.delta,s.lo,s.hi,s.tailDelta,s.fillRatio,
                            s.active,s.violations,s.maxDrawdown,s.baseMaxDrawdown,s.pass(f)));
                }
            }
        }
        return results;
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("GuardStudy select|confirm output-folder");
        Path out = Path.of(args[1]);
        Files.createDirectories(out);
        Path lock = out.resolve("validation-lock.txt");
        if (args[0].equals("select")) {
            List<String> variants = List.of(MILD,FIRM);
            Summary[][] dev = run(out,0,variants);
            int best = -1;
            for (int i = 0; i < variants.size(); i++) {
                if (dev[i][0].participation(0) && dev[i][1].participation(1)
                        && (best == -1 || dev[i][1].delta > dev[best][1].delta)) best = i;
            }
            String candidate = best < 0 ? MILD : variants.get(best);
            Summary[] val = run(out,1,List.of(candidate))[0];
            boolean passed = best >= 0 && val[0].pass(0) && val[1].pass(1);
            Files.writeString(lock, candidate + "\n" + (passed ? candidate : BASE) + "\n");
        } else if (args[0].equals("confirm")) {
            var lines = Files.readAllLines(lock);
            if (lines.size() != 2 || !List.of(MILD,FIRM).contains(lines.get(0))
                    || !List.of(BASE,lines.get(0)).contains(lines.get(1)))
                throw new IllegalArgumentException("invalid validation lock");
            Summary[] finalStats = run(out,2,List.of(lines.get(0)))[0];
            String eligible = finalStats[0].pass(0) && finalStats[1].pass(1) ? lines.get(1) : BASE;
            Files.writeString(out.resolve("confirmation-decision.txt"), eligible + "\n");
        } else throw new IllegalArgumentException("expected select or confirm");
    }
}
