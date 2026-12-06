# Final financial and execution audit

Reviewed the single-writer ledger, matching engine, execution gateway and independent risk gate at baseline fc87283. Traced orders through the shared tournament book, fills back into the participant ledger, and terminal inventory into the modeled closing auction.

## Corrected admission defects

1. **Gross fees could overflow even when net cash fit.** With fee 2^62 and a two-lot sale at one tick, worst cash debit is 2^63 − 2. The old risk check admitted it, but the gross commission is 2^63. A fill would have failed ledger settlement after matching. The tracker and risk gate now check whether all pending lots plus the proposed quantity can accrue fees within the remaining ledger capacity. Acknowledged but undelivered fills still consume capacity. Subtracting each side's quantity from available lots avoids overflow when checking the bound.
2. **Credits from pending sales could overflow cash.** Starting at MAX_LONG − 100 with a one-tick fee, selling two lots at 51 ticks consumes all space for positive cash credits. A second one-lot sale at two ticks would overflow if both orders executed. The risk gate and tracker reserve the potential positive proceeds of all passive sales. Partial fills and cancellations release the corresponding capacity. Cancellation requests retain reservations until confirmed.

Three focused RiskTest regressions reproduce gross-fee overflow, fee capacity across delayed settlement, and pooled sale proceeds through partial cancellation. The tournament's configured limits are much narrower than the failing examples. The admission checks add constant time and constant per-tracker storage.

## Verified behavior

| Component | Evidence |
|---|---|
| Book | A seeded linear reference matcher checks price priority, FIFO, maker execution price, partial fills, cancellation and self-match prevention. A rejected depth overflow leaves state retryable. |
| Ledger | Seeded two-party tests check inventory conservation and cash plus fees. Replay, conflicting execution IDs, cumulative overfill, overflow rollback and terminal mark arithmetic have explicit assertions. |
| Order tracker | Regression tests exercise a fill before acknowledgement, partial fills during cancellation, cancellation acknowledgement preceding remaining fills, duplicate delivery, rejection and failed posting. |
| Risk | Worst-case exposure checks test all reachable fill subsets over a bounded inventory range. Opposing orders cannot offset each other for admission. Quantity, data age, notional and funded cash checks run independently of quote policy. |
| Liquidation | The shared tournament first cancels or expires every in-flight order. A position of either sign consumes up to configured depth at each successive one-tick-worse closing level and pays its per-lot fee. Closing cost is deducted once from marked equity. Historical intraday fees and terminal liquidation cost are distinct output fields. Legacy replay uses its separately documented one-level closing model. |

The six focused suites ran 28 tests with zero failures or errors under Java 17. Reproduce from the repository with the Maven wrapper and goals `"-Dtest=RiskTest,AccountTest,OrderTrackerTest,BookTest,LegacyAttributionTest,DomainTest" verify`. TournamentTest also checks exact closing-cost units and delayed fills.

The positive-proceeds bound applies to maker orders executing at their posted price. An adapter that allows actively crossing sales must also bound execution-price improvement or adopt wider accounting units. Both local tournament and legacy strategy submissions use post-only checks. Venue fees, queue conventions and liquidation remain local assumptions.
