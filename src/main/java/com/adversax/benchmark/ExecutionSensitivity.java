package com.adversax.benchmark;

import com.adversax.simulation.*;
import java.util.Locale;

/** Stress locked widths on new seeds. No selection or parameter fitting here. */
public final class ExecutionSensitivity {
    public static void main(String[] args) {
        System.out.println("strategy,halfSpread,sweepTicks,fee,delay,runs,meanLiquidationPnl,worstLiquidationPnl,meanDrawdown,filledLotsPerStep");
        for (String strategy : new String[]{"fixed","as","adaptive"}) {
            for (int sweep : new int[]{3,5,100}) {
                for (int fee : new int[]{0,1}) {
                    for (int delay : new int[]{0,2}) measure(strategy,sweep,fee,delay);
                }
            }
        }
    }
    private static void measure(String strategy, int sweep,int fee,int delay) {
        long total=0,worst=Long.MAX_VALUE,filled=0,drawdown=0;
        int count=0;
        for (int seed=2001; seed<=2012; seed++) {
            for (String scenario : new String[]{"normal","competitive","toxic","thin","shock","latency"}) {
                var config = new Config(seed,500,scenario,strategy,3,4,30,1_000_000,fee,delay,10_000,sweep);
                Result r = Simulation.run(config);
                count++;
                total += r.liquidationPnl();
                worst = Math.min(worst,r.liquidationPnl());
                drawdown += r.drawdown();
                filled += r.filledLots();
            }
        }
        System.out.printf(Locale.ROOT,"%s,3,%d,%d,%d,%d,%.2f,%d,%.2f,%.4f%n",
                strategy,sweep,fee,delay,count,(double)total/count,worst,(double)drawdown/count,filled/(500.0*count));
    }
}
