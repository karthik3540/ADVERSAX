package com.adversax;

import com.adversax.simulation.*;
import java.nio.file.*;
import java.io.Reader;
import java.util.*;

public final class Main {
    private Main() {}
    public static void main(String[] args) throws Exception {
        Properties p = new Properties();
        for (String arg : args) {
            if (arg.contains("=")) {
                String[] pair = arg.split("=",2);
                p.setProperty(pair[0],pair[1]);
            } else try (Reader in = Files.newBufferedReader(Path.of(arg))) { p.load(in); }
        }
        var keys = Set.of("seed","steps","scenario","strategy","halfSpread","size","limit","cash","fee","latency","stopLoss","sweepTicks");
        for (String key : p.stringPropertyNames())
            if (!keys.contains(key)) throw new IllegalArgumentException("unknown option " + key);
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
