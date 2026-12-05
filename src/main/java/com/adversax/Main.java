package com.adversax;

import com.adversax.simulation.*;
import com.adversax.tournament.Rules;
import com.adversax.tournament.Tournament;
import java.nio.file.*;
import java.io.Reader;
import java.util.*;

public final class Main {
    private Main() {}
    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("tournament")) {
            tournament(readOptions(Arrays.copyOfRange(args,1,args.length)));
            return;
        }
        Properties p = readOptions(args);
        legacy(p);
    }
    private static Properties readOptions(String[] args) throws Exception {
        Properties p = new Properties();
        for (String arg : args) {
            if (arg.contains("=")) {
                String[] pair = arg.split("=",2);
                p.setProperty(pair[0],pair[1]);
            } else try (Reader in = Files.newBufferedReader(Path.of(arg))) { p.load(in); }
        }
        return p;
    }
    private static void validateKeys(Properties p, Set<String> keys) {
        for (String key : p.stringPropertyNames())
            if (!keys.contains(key)) throw new IllegalArgumentException("unknown option " + key);
    }
    private static void tournament(Properties p) {
        validateKeys(p,Set.of("seed","steps","fee","submitDelay","cancelDelay","depth","sweep","volatility","informedPct","makers"));
        var rules = new Rules(number(p,"seed",72),integer(p,"steps",800),integer(p,"fee",1),
                integer(p,"submitDelay",1),integer(p,"cancelDelay",2),integer(p,"depth",5),
                integer(p,"sweep",5),integer(p,"volatility",2),integer(p,"informedPct",35));
        var makers = Arrays.stream(p.getProperty("makers","v2-no-spread,v2,fixed,as,adaptive").split(",",-1))
                .map(String::trim).toList();
        var results = Tournament.run(rules,makers);
        System.out.println("seat,model,rank,netLiquidationPnl,drawdown,peakInventory,filledLots,adverseCost,fees,retainedSides,liquidationCost,violations");
        for (int i=0; i<results.size(); i++) {
            var s = results.get(i);
            long above = results.stream().filter(t->t.net()>s.net()).count();
            long tied = results.stream().filter(t->t.net()==s.net()).count();
            double rank = 1 + above + .5*(tied-1);
            System.out.printf(Locale.ROOT,"%d,%s,%.1f,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",i,s.strategy(),rank,
                    s.net(),s.drawdown(),s.peakInventory(),s.filled(),s.adverseCost(),s.fees(),
                    s.retainedSides(),s.liquidationCost(),s.violations());
        }
    }
    private static void legacy(Properties p) {
        validateKeys(p,Set.of("seed","steps","scenario","strategy","halfSpread","size","limit","cash","fee","latency","stopLoss","sweepTicks"));
        Config d = Config.sample();
        Config c = new Config(number(p,"seed",d.seed()), integer(p,"steps",d.steps()),
                p.getProperty("scenario",d.scenario()), p.getProperty("strategy",d.strategy()),
                integer(p,"halfSpread",d.halfSpread()), integer(p,"size",d.size()),integer(p,"limit",d.limit()),
                number(p,"cash",d.cash()),integer(p,"fee",d.fee()),integer(p,"latency",d.latency()),
                number(p,"stopLoss",d.stopLoss()),integer(p,"sweepTicks",d.sweepTicks()));
        Result result = Simulation.run(c);
        System.out.println("seed,steps,scenario,strategy," + Result.header());
        System.out.println(c.seed()+","+c.steps()+","+c.scenario()+","+c.strategy()+","+result.csv());
    }
    private static long number(Properties p,String key,long value) {
        return Long.parseLong(p.getProperty(key,Long.toString(value)));
    }
    private static int integer(Properties p,String key,int value) {
        return Math.toIntExact(number(p,key,value));
    }
}
