# AI assistance audit
OpenAI Codex (GPT-6) implemented the Java code, automated tests, experiments and draft documentation. Separate Codex agents developed the book, account/execution, strategy and evaluation packages. No candidate identity or personal debugging experience has been inferred.

| Diagnosis | Correction and regression |
|---|---|
| The original sell-side risk path assumed every sell generates cash. At a sell limit of 1 and fee of 10, two lots can consume 18 tick-lots already reserved for other orders. | Reserve potential sell fee shortfall. RiskTest.sellFeeAbovePriceCannotSpendCashReservedForAnotherOrder exercises the conflict. |
| Under extreme inventory, floating-point precision in the AS reservation-price shift erased the spread. Tick projection could produce a locked bid and offer. | Suppress locked or crossed quote pairs after projection. ModelStrategyTest exercises lawful extreme inputs and the collapsed-offset case. |

Review these cases against the regression tests before the live defense. The candidate should be able to trace each fix from the input order or market observation through the final state.
