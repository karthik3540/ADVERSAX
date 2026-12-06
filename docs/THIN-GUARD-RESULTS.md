# Thin-market safeguard results

The incumbent **v2-no-spread remains selected**. The optional two-lot safeguard reduced several measures of downside, but its thin-informed paired net advantage was uncertain in both validation and confirmation. Absolute mean net remained negative in that family.

## What the safeguard can observe

Only an executed own fill sends the policy its side, executed price, quantity and venue step. The first valid public midpoint at a strictly later step matures its signed markout: midpoint minus execution price for a buy, execution price minus midpoint for a sell. Quantities weight executions maturing together on each side. The first observation initializes that side’s estimate; subsequent completed observations update it with weight 0.30. Delayed scheduling can change the age of this measurement. Terminal fills lacking a subsequent midpoint never enter the decision.

The overlay retains the incumbent’s prices. It caps the size on a particular side only when **all** of these conditions hold:

* At least two completed observations exist for that side, and its estimated signed markout is below −0.4 ticks per lot.
* Combined best depth after subtracting the agent’s own displayed leaves is at most 14 lots, and the shallower side has at most four lots.
* The EWMA of absolute midpoint change per elapsed step is at least 1.2 ticks (weight 0.30, capped input of 20 ticks per step).
* Completed signed volume points toward that vulnerable side or a fill on it would increase existing directional exposure. The direction signal is a 0.40-weight EWMA of tanh(signed volume / max(1, half the combined depth)), with thresholds ±0.1.

Mild caps at two lots and firm at one. The existing independent risk engine can further restrict submissions. Changing leaves can sacrifice FIFO priority, so the comparison includes the resulting cost. This overlay cannot recognize a new adverse regime until actual matured fills supply evidence.

## Matched findings

Numbers below are paired, world-averaged tick-lots per 300 intervals. Each world averages four roster positions. The interval is a paired percentile bootstrap over independent seeded worlds. Positive lower-tail deltas favor the overlay.

| Split and family | Worlds | Mild minus incumbent, mean net [95% interval] | Lowest-quintile net delta | Fill volume retained |
|---|---:|---:|---:|---:|
| Development ordinary | 12 | −14.67 [−39.23, 8.31] | −35.50 | 98.37% |
| Development thin-informed | 12 | +39.15 [−13.48, 116.83] | +166.33 | 98.02% |
| Validation ordinary | 16 | +8.06 [−17.70, 37.19] | +57.94 | 99.70% |
| Validation thin-informed | 16 | +7.94 [−43.13, 63.31] | +17.50 | 98.24% |
| Confirmation ordinary | 32 | +6.54 [−14.18, 30.47] | +22.89 | 99.52% |
| Confirmation thin-informed | 32 | +23.45 [−19.08, 77.59] | +58.79 | 97.02% |

Development also evaluated firm, with mean differences of −19.92 ordinary and +25.33 thin-informed. Mild advanced under the registered participation and thin-mean rule. Validation’s thin interval included zero, so the incumbent was locked before confirmation. In confirmation, mild passed the ordinary noninferiority and both volume gates. Worst individual seat drawdown in thin markets fell from 1,452 to 1,054 tick-lots. The thin positive-confidence criterion still failed. Both policies recorded zero risk violations.

On confirmation ordinary markets the incumbent earned +248.00 on average and mild +254.54. On thin-informed markets those means were −252.69 and −229.23. The worst thin seat lost 1,303 with the incumbent and 1,011 with mild. Thin-world participation was 96.875% for mild. Thin aggregate adverse movement per seat averaged 89.49 tick-lots for the incumbent and 90.05 for mild. Lower total net losses thus do not establish a reduction in every adverse-selection metric.

## Reproduction and audit

Build once with the Maven wrapper. The two commands separate validation locking from confirmation.

```sh
java -Xmx512m -cp target/adversax-1.0.0.jar com.adversax.benchmark.GuardStudy select target/guard-study
java -Xmx512m -cp target/adversax-1.0.0.jar com.adversax.benchmark.GuardStudy confirm target/guard-study
```

THIN-GUARD-PROTOCOL.md defines the splits and gates. reports/thin-guard contains all seat-level observations, split summaries and both decisions. The experimental classes used the venue’s corrected zero-delay arrival ordering. ThinGuardTest verifies that same-step observations cannot mature a fill, a second separately matured observation is required, the opposite side retains its size, deeper liquidity restores the baseline, and stale callbacks are rejected. An extreme-price regression exercises every EdgePolicy ablation at near-maximum integer prices, volumes and inventory, checking that each surviving order is passive and its integer notional fits in a signed long. The normal account bounds remain much narrower.

A code review found that the overlay initially continued updating its own predictors after the base policy rejected a malformed resting-order representation. It now checks the same validation function before updating. This keeps malformed observations out of both sets of predictors. Experimental outcomes remain specific to this generator and these held-out seeds.
