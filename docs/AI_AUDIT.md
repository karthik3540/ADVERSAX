# AI assistance audit
OpenAI Codex (GPT-6) implemented the Java code, automated tests, experiments and draft documentation. Separate Codex agents developed the book, account/execution, strategy and evaluation packages. No candidate identity or personal debugging experience has been inferred.

| Diagnosis | Correction and regression |
|---|---|
| The original sell-side risk path assumed every sell generates cash. At a sell limit of 1 and fee of 10, two lots can consume 18 tick-lots already reserved for other orders. | Reserve potential sell fee shortfall. RiskTest.sellFeeAbovePriceCannotSpendCashReservedForAnotherOrder exercises the conflict. |
| Under extreme inventory, floating-point precision in the AS reservation-price shift erased the spread. Tick projection could produce a locked bid and offer. | Suppress locked or crossed quote pairs after projection. ModelStrategyTest exercises lawful extreme inputs and the collapsed-offset case. |

Review these cases against the regression tests before the live defense. The candidate should be able to trace each fix from the input order or market observation through the final state.

### V2 audit and continuous integration
Codex agents independently audited the historical exchange, constructed a common multi-maker venue and implemented the expected-edge policy. The root agent defined the evaluation split and checked the results. Historical signed volume missed marketable background replenishment. LegacyAttributionTest reconstructs a known four-lot background buy plus a one-lot IOC sell. TournamentTest compares market observations with an independent execution listener.

During venue review an unchanged original order quantity could retain FIFO priority after a partial fill even when the desired quantity exceeded current leaves. The venue now compares desired quantity with actual remaining lots. The partial-resize regression verifies a new submission.

Initial GitHub Linux verification failed during the sample step. Review found that Maven Wrapper switches from ZIP to tar.gz without unzip but originally had only the ZIP digest. The build now pins each archive's own SHA-256. The tar archive was independently checked against the published SHA-512. The Linux wrapper job and a separate Docker build-and-run job both passed at 154539b.
