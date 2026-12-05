package com.adversax.simulation;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Replays frozen AS hyperparameters. The CSV partitions every trial into disjoint execution-distance bins. */
public final class LegacyAudit {
    private LegacyAudit() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 1) throw new IllegalArgumentException("Usage: LegacyAudit <output.csv>");
        Path output = Path.of(args[0]);
        if (output.getParent() != null) Files.createDirectories(output.getParent());
        try (BufferedWriter writer = Files.newBufferedWriter(output)) {
            writer.write("split,seed,scenario,steps,sweep,fee,delay,distance_ticks,fills,lots,background_aggressor_lots,max_distance,fill_edge,new_fill_move,prior_inventory_carry,fees,terminal_cost,liquidation_pnl,bucket_terminal_inventory\n");
            for (int firstSeed : new int[]{1001, 2001}) {
                String split = firstSeed == 1001 ? "heldout" : "sensitivity";
                for (int seed = firstSeed; seed < firstSeed + 12; seed++) {
                    for (String scenario : new String[]{"normal","competitive","toxic","thin","shock","latency"}) {
                        for (int sweep : new int[]{3, 100}) {
                            for (int fee : new int[]{0, 1}) {
                                var c = new Config(seed,500,scenario,"as",3,4,30,1_000_000L,fee,0,10_000L,sweep);
                                var observation = new LegacyAttribution(c);
                                Simulation.audit(c, new Tape(c)::next, observation);
                                for (var b : observation.buckets) {
                                    writer.write(split + "," + seed + "," + scenario + ",500," + sweep + "," + fee
                                            + ",0," + b.label + "," + b.fills + "," + b.lots + "," + b.refreshLots
                                            + "," + b.peakDistance + "," + b.edge + "," + b.newFillMove + "," + b.carry
                                            + "," + b.fees + "," + b.exit + "," + b.liquidationPnl()
                                            + "," + b.inventory + "\n");
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
