package com.adversax.benchmark;

import com.adversax.tournament.Rules;
import com.adversax.tournament.Tournament;
import java.nio.file.*;
import java.io.*;
import java.util.*;


/** Compare policies by replacing one seat. Units of statistical replication are seeded worlds. */
public final class LeagueEvaluation {
    static final List<String> MODELS = List.of("fixed","inventory","as","flow","adaptive",
            "v2-no-microprice","v2-no-ofi","v2-no-toxicity","v2-no-inventory","v2-no-spread",
            "v2-no-size","v2-no-fee","v2-no-fill","v2-no-queue","v2-no-regime","v2");
    private static final List<String> OPPONENTS = List.of("fixed","inventory","as","flow","adaptive","volatility");
    private static final int STEPS = 300;
    private LeagueEvaluation() {}

    record World(String family, Rules rules, List<String> peers) {}
    record Trial(int world, long net, double relativeRank, double rank, long drawdown, long inventory,
                 long adverse, long lots, long violations) {}
    record Summary(double mean, double median, double tail, double relativeRank, double adverse,
                   long worstDrawdown, long peakInventory, double volume, double active, long violations) {
        boolean eligible() { return violations == 0 && volume >= .05 && active >= .75; }
        double[] losses() { return new double[]{-mean,-median,-tail,relativeRank,adverse,worstDrawdown,peakInventory}; }
    }

    static World world(int split, int index) {
        SplittableRandom r = new SplittableRandom(1801501L + 100_003L * split + 991L * index);
        long seed = r.nextLong();
        int fee = r.nextInt(2), submit = r.nextInt(3), cancel = r.nextInt(3);
        int depth = r.nextInt(3,11), sweep = r.nextInt(2,9), vol = r.nextInt(1,4), informed = r.nextInt(10,56);
        String family = "mixed";
        if (split == 2 && index % 2 == 1) {
            if (index % 4 == 1) {
                family = "thin-informed";
                depth = 2; vol = r.nextInt(4,6); informed = r.nextInt(65,81);
            } else {
                family = "costly-latent";
                fee = 2; cancel = 4; submit = r.nextInt(3,5);
            }
        }
        List<String> pool = new ArrayList<>(OPPONENTS);
        Collections.shuffle(pool, new Random(r.nextLong()));
        int peers = r.nextInt(3,6);
        return new World(family,new Rules(seed,STEPS,fee,submit,cancel,depth,sweep,vol,informed),
                List.copyOf(pool.subList(0,peers)));
    }

    public static void main(String[] args) throws IOException {
        if (args.length > 1) throw new IllegalArgumentException("LeagueEvaluation [output-directory]");
        Path out = Path.of(args.length == 0 ? "target/league" : args[0]);
        Files.createDirectories(out);
        try (var raw = Files.newBufferedWriter(out.resolve("seat-trials.csv"));
             var summary = Files.newBufferedWriter(out.resolve("split-summary.csv"))) {
            raw.write("split,world,family,seed,fee,submitDelay,cancelDelay,depth,sweep,volatility,informedPct,roster,focalSeat,model,net,rank,relativeRank,drawdown,peakInventory,adverseCost,filled,violations\n");
            summary.write("split,model,worlds,seatRuns,mean,median,lower20mean,relativeRank,adversePerLot,worstDrawdown,peakInventory,lotsPerStep,activeFraction,violations,eligible,ordinalScore\n");
            var dev = runSplit(0,"development",18,MODELS,raw);
            var devOrder = summarize("development",dev,summary);
            List<String> shortlist = new ArrayList<>(devOrder.stream().limit(4).toList());
            devOrder.stream().filter(m -> !m.startsWith("v2")).findFirst().ifPresent(m -> {
                if (!shortlist.contains(m)) shortlist.add(m);
            });
            var val = runSplit(1,"validation",24,shortlist,raw);
            var valOrder = summarize("validation",val,summary);
            String winner = valOrder.isEmpty() ? "none" : valOrder.get(0);
            Files.writeString(out.resolve("selection.txt"), "developmentFinalists="+String.join(",",shortlist)
                    +"\nvalidationWinner="+winner+"\n");
            var test = runSplit(2,"final",40,MODELS,raw);
            summarize("final",test,summary);
            pairedReport(out,test);
            System.out.println("Locked validation selection = " + winner + ". Results in " + out);
        }
    }

    static Map<String,List<Trial>> runSplit(int split, String label, int count, List<String> models,
                                             Writer raw) throws IOException {
        Map<String,List<Trial>> all = new LinkedHashMap<>();
        for (String model : models) all.put(model,new ArrayList<>());
        for (int i = 0; i < count; i++) {
            World w = world(split,i);
            for (String model : models) {
                List<String> seats = new ArrayList<>(w.peers());
                seats.add(0,model);
                for (int seat=0; seat<seats.size(); seat++) {
                    if (seat > 0) Collections.rotate(seats,1);
                    var results = Tournament.run(w.rules(),seats);
                    var focal = results.get(seat);
                    long greater = results.stream().filter(x -> x.net()>focal.net()).count();
                    long equal = results.stream().filter(x -> x.net()==focal.net()).count();
                    double rank = 1 + greater + (equal-1)*.5;
                    Trial t = new Trial(i,focal.net(),(rank-1)/(seats.size()-1),rank,focal.drawdown(),
                            focal.peakInventory(),focal.adverseCost(),focal.filled(),focal.violations());
                    all.get(model).add(t);
                    Rules r = w.rules();
                    raw.write(String.join(",",label,""+i,w.family(),""+r.seed(),""+r.fee(),""+r.submitDelay(),
                            ""+r.cancelDelay(),""+r.depth(),""+r.sweep(),""+r.volatility(),""+r.informedPct(),
                            String.join("|",seats),""+seat,model,""+t.net(),""+rank,""+t.relativeRank(),
                            ""+t.drawdown(),""+t.inventory(),""+t.adverse(),""+t.lots(),""+t.violations())+"\n");
                }
            }
        }
        return all;
    }

    static Summary stats(List<Trial> rows) {
        long[] net = rows.stream().mapToLong(Trial::net).sorted().toArray();
        int n = net.length;
        long lots = rows.stream().mapToLong(Trial::lots).sum();
        return new Summary(Arrays.stream(net).average().orElseThrow(),
                .5*net[(n-1)/2]+.5*net[n/2],Arrays.stream(net,0,(n+4)/5).average().orElseThrow(),
                rows.stream().mapToDouble(Trial::relativeRank).average().orElseThrow(),
                lots==0 ? 0 : (double)rows.stream().mapToLong(Trial::adverse).sum()/lots,
                rows.stream().mapToLong(Trial::drawdown).max().orElseThrow(),
                rows.stream().mapToLong(Trial::inventory).max().orElseThrow(),
                lots/(double)(STEPS*n),(double)rows.stream().filter(t->t.lots()>0).count()/n,
                rows.stream().mapToLong(Trial::violations).sum());
    }

    private static List<String> summarize(String split,Map<String,List<Trial>> rows,Writer out) throws IOException {
        Map<String,Summary> stats = new LinkedHashMap<>();
        rows.forEach((name,trials)->stats.put(name,stats(trials)));
        List<String> eligible = new ArrayList<>(stats.keySet().stream().filter(n->stats.get(n).eligible()).toList());
        Map<String,Double> score = new HashMap<>();
        for (String n : eligible) {
            double[] loss = stats.get(n).losses();
            double ranks = 0;
            for (int k=0;k<loss.length;k++) {
                double rank = 1;
                for (String peer : eligible) {
                    if (peer.equals(n)) continue;
                    double other = stats.get(peer).losses()[k];
                    if (other < loss[k]) rank++;
                    if (other == loss[k]) rank += .5;
                }
                ranks += rank;
            }
            score.put(n,ranks/loss.length);
        }
        for (String n : stats.keySet()) {
            Summary s = stats.get(n);
            var ts = rows.get(n);
            out.write(String.format(Locale.ROOT,"%s,%s,%d,%d,%.6f,%.6f,%.6f,%.6f,%.6f,%d,%d,%.6f,%.6f,%d,%s,%s%n",
                    split,n,ts.stream().map(Trial::world).distinct().count(),ts.size(),s.mean(),s.median(),s.tail(),
                    s.relativeRank(),s.adverse(),s.worstDrawdown(),s.peakInventory(),s.volume(),s.active(),
                    s.violations(),s.eligible(),score.containsKey(n)?score.get(n):""));
        }
        List<String> ordered = new ArrayList<>();
        while (!eligible.isEmpty()) {
            double best = eligible.stream().mapToDouble(score::get).min().orElseThrow();
            String next = eligible.stream().filter(s -> score.get(s)<=best+.25)
                    .min(Comparator.comparingInt(MODELS::indexOf)).orElseThrow();
            ordered.add(next);
            eligible.remove(next);
        }
        return ordered;
    }

    private static void pairedReport(Path out,Map<String,List<Trial>> test) throws IOException {
        try (var paired = Files.newBufferedWriter(out.resolve("paired-final.csv"));
             var ranks = Files.newBufferedWriter(out.resolve("rank-distribution.csv"))) {
            paired.write("model,reference,worlds,meanNetDelta,bootstrapLow95,bootstrapHigh95\n");
            ranks.write("model,rank,seatRuns\n");
            for (String model : test.keySet()) {
                var ts = test.get(model);
                var distribution = new TreeMap<Double,Integer>();
                ts.forEach(t -> distribution.merge(t.rank(),1,Integer::sum));
                for (var e : distribution.entrySet()) ranks.write(model+","+e.getKey()+","+e.getValue()+"\n");
                for (String ref : List.of("fixed","v2")) {
                    var baseline = test.get(ref);
                    double[] delta = new double[40];
                    int[] counts = new int[40];
                    for (int i=0;i<ts.size();i++) {
                        Trial t = ts.get(i);
                        delta[t.world()] += t.net()-baseline.get(i).net();
                        counts[t.world()]++;
                    }
                    for (int i=0;i<delta.length;i++) delta[i] /= counts[i];
                    SplittableRandom rng = new SplittableRandom(9487);
                    double[] boot = new double[2000];
                    for (int i=0;i<boot.length;i++) {
                        for (int j=0;j<delta.length;j++) boot[i]+=delta[rng.nextInt(delta.length)];
                        boot[i]/=delta.length;
                    }
                    Arrays.sort(boot);
                    paired.write(String.format(Locale.ROOT,"%s,%s,40,%.6f,%.6f,%.6f%n",model,ref,
                            Arrays.stream(delta).average().orElseThrow(),boot[49],boot[1949]));
                }
            }
        }
    }
}
