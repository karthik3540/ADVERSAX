# Tournament results and defense

The development and validation process selected **v2-no-spread** before running the final worlds. It keeps a two-tick target half-spread with outward rounding on half-ticks. It evaluates expected edge to choose quantity, retain an order or withdraw. Dropping the search over quote prices removes one source of error when deeper queues and taker willingness are poorly observed.

| Policy | Mean net | Median net | Worst-fifth mean | Lots per step |
|---|---:|---:|---:|---:|
| Selected fixed-width V2 | 9.02 | −37 | −614.38 | 0.551 |
| Full V2 | −207.80 | −46 | −1,239.07 | 0.599 |
| Legacy adaptive | −103.05 | −19 | −694.10 | 0.272 |
| Avellaneda–Stoikov | −217.38 | −116 | −788.24 | 0.556 |
| Fixed baseline | −442.22 | −106 | −2,303.36 | 0.757 |

These are seat-weighted results over 206 final seat-runs per model in 40 worlds. The selected model had peak inventory 21 of 30, worst drawdown 1,639, adverse cost 0.493 ticks per filled lot, and zero reported invariant breaches. It placed first 68 times, second 35, third 30, fourth 43, fifth 22 and sixth 8. Different rosters have four to six seats. The selected model's relative rank averaged 0.405 on a scale from 0 (first) to 1 (last). Positive mean profitability coexists with a negative median and substantial tail losses.

Mean net by execution environment was +198.40 in the mixed family (103 seat-runs), −388.84 in thin informed markets (50) and +16.32 in the high-fee delayed family (53). Across equally weighted worlds, the selected policy beat fixed by 450.25 on average, paired 95% bootstrap interval [156.62, 787.69], and full V2 by 221.54 [72.94, 393.85]. Equal-world paired deltas and pooled seat means weight roster sizes differently.

## Removing one V2 component
Each row reports mean net P&L change relative to full V2, averaging paired seat differences within a world first. Positive values favor removing the component. The final worlds were used for diagnosis only.

| Removed component | Mean change | 95% paired bootstrap interval |
|---|---:|---:|
| Microprice adjustment | +21.46 | [−46.65, +91.86] |
| Order-flow imbalance | −53.57 | [−135.45, +19.70] |
| Side-specific toxicity | −365.96 | [−553.94, −197.11] |
| Inventory penalty | −77.33 | [−231.30, +77.91] |
| Dynamic spread | +221.54 | [+72.94, +393.85] |
| Dynamic size | −1.57 | [−50.21, +50.96] |
| Fee awareness | −99.98 | [−172.40, −31.76] |
| Fill-probability model | +24.49 | [−200.99, +248.39] |
| Queue-aware retention | −32.71 | [−110.11, +51.80] |
| Regime adjustment | −225.32 | [−355.58, −108.02] |

The fill-probability ablation traded only 0.099 lots per step. Its near-zero median alone would be a poor criterion for a liquidity provider. The data provide clearer support for fee awareness and toxicity protection than for dynamic sizing. Multiple comparisons and dependence on one generator limit generalization.

## Runtime and reproducibility
The 5,280 paired seat-runs across development, validation and final evaluation were replayed. Five deterministic league files and the separate attribution CSV reproduced byte-for-byte on the same Windows host. The profile used Windows, Temurin 17.0.11+9, Intel family 6 model 154, 12 logical processors, a 256 MB initial and 768 MB maximum JVM heap, three warmups and seven measured runs at each size. Median throughput was 43,792 steps/s at 300 steps and 82,224 at 3,000 steps. A step includes all five makers, exchange messages, risk and accounting. Timing is wall clock; larger runs amortize fixed and JIT costs. These are offline rates. The original reports/timing.csv measures the older simulator separately.

## Questions for the live defense
* **Why did the first AS experiments look much stronger?** Trace a shallow top level, a large aggressive order and the next resting AS quote. A generous IOC price cap allows extreme maker-price trades. The signed attribution separates gross edge from adverse movement and carry.
* **Can a participant benefit from its seat?** Arrival order matters inside one path. Every seat uses the same rules and snapshot, and each candidate rotates through every position against the same peer roster.
* **Why is retention an economic decision?** An identical live order may already be near the front of the queue. Replacing it requeues the leaves and can leave the maker exposed during cancellation latency.
* **Where does the evaluation remain optimistic?** Hidden liquidity, strategic opponent adaptation and real transport are absent. Queue volume ahead is available and the closeout schedule is uniform across makers. Thin, informed execution environments already produce material losses.
* **What would warrant changing the selected policy?** Define a new validation/final split or use genuinely new observations. Keep the current final set as a published diagnostic. Validate execution probability by distance, queue and regime before increasing model complexity.
