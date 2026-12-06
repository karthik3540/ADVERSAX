# Venue assumptions and submission checks
The assignment specifies an adversarial market maker, resilience to toxic flow, out-of-sample evaluation, and entry into the live tournament. It leaves asset, transport, order/event schema, matching, tick and lot sizes, capital, fees and rebates, position limits, order-rate limits, latency, liquidity obligations, liquidation and scoring unspecified.

The table describes the historical simulator. The default multi-maker sample uses the shared gateway, fee and closing schedule in [TOURNAMENT.md](TOURNAMENT.md).

| Subject | Local convention | Consequence |
|---|---|---|
| Instrument | One instrument in integer price ticks and lots. Cash is tick-lots. | No currency conversion, coupon, or fractional-lot convention. |
| Market | Visible limit book, price then insertion order, maker's price, partial fills, cancel incoming residual on self-match. External marketable limits have IOC behavior. | Freshness, queues and available depth affect fills. |
| Participants | Background liquidity replenishes every step. Aggressive flow can persist and precede a correlated reference move. | Seeds provide reproducible stress; these distributions are synthetic. |
| Risk | Separate maximum position, size and cash reservation. Shorts permitted within the position limit. Per-order notional cap 100 million tick-lots. At most one bid and one offer per decision. | A position at the short limit can still repurchase. Outstanding orders consume capacity. |
| Fees | Flat nonnegative fee per lot on either side, zero in the default sample. | Proportional schedules, maker rebates and actual fees require venue details. |
| Clock | A step is an event interval. The two quotes can refresh once per step. Configurable cancellation delay keeps old quotes executable, and blocks replacement until reconciliation. | A delayed cancellation exposes the old price. |
| Equity | Mark inventory at the simulator reference after flow. Charge signed inventory the final external half-spread and per-lot fee to report liquidation P&L. | This is a modeled terminal auction with unlimited closing depth. Intraday drawdown uses marked equity. |
| Performance | Rank only on preregistered local evaluation criteria and report participation. | No estimate of tournament rank or official score. |

## Execution sensitivity
The end-of-interval reference is a venue settlement mark used by the independent drawdown control and evaluation. The strategy receives public quotes and past aggressive volume. A taker sweeps at most sweepTicks from the interval reference. A large cap can reward very distant passive quotes once better depth is exhausted. This effect dominates the AS result in the sensitivity grid.

## Organizer handoff
The official PDF says Sunday at 5:00 PM IST and gives no calendar date. Confirm the relevant Sunday with the coordinator. Supply candidate full name, college and roll number, Problem 3 title, reviewer-accessible repository URL and the exact frozen SHA. The official schema accepts 7–40 SHA characters in the write-up. Use the full SHA in the handoff. Verify the deadline before creating a submission revision. Freeze the submitted branch at cutoff. The owner controls publication and submission.
