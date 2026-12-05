package com.adversax.tournament;

/** Amounts in tick-lots. Positive adverseCost means inventory moved against its maker after fills. */
public record Standing(String strategy, long net, long drawdown, long peakInventory, long filled,
                       long adverseCost, long violations, long fees, long quotedSteps, long retainedSides,
                       long submissions, long rejects, long terminalInventory, long liquidationCost) {}
