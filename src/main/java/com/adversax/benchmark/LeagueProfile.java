package com.adversax.benchmark;

import com.adversax.tournament.Rules;
import com.adversax.tournament.Tournament;
import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.Locale;

/** Synchronous end-to-end profile. The timer includes all five makers and accounting. */
public final class LeagueProfile {
    private static final List<String> MAKERS = List.of("v2-no-spread","v2","fixed","as","adaptive");
    public static void main(String[] args) {
        System.out.println("steps,repeat,seed,elapsedNs,stepsPerSecond,filledLots,gcMillis");
        for (int steps : new int[]{300,3000}) {
            for (int i=-3;i<7;i++) {
                long seed = 100+i;
                Rules rules = new Rules(seed,steps,1,1,2,5,5,2,35);
                long before = gcMillis(), start = System.nanoTime();
                var result = Tournament.run(rules,MAKERS);
                long elapsed = System.nanoTime()-start;
                if (i>=0) System.out.printf(Locale.ROOT,"%d,%d,%d,%d,%.2f,%d,%d%n",steps,i,seed,elapsed,
                        steps*1e9/elapsed,result.stream().mapToLong(s->s.filled()).sum(),gcMillis()-before);
            }
        }
    }
    private static long gcMillis() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(b->Math.max(0,b.getCollectionTime())).sum();
    }
}
