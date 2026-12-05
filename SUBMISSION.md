# Problem 3 — Adversarial Market-Making Agent
Candidate Name: [candidate to supply]

Institution & Roll Identifier: [college | roll number]

GitHub Repository Link: https://github.com/karthik3540/ADVERSAX

Target Commit Hash: [candidate to freeze before the confirmed cutoff]

## 1. Problem Definition
Provide executable two-sided liquidity while managing the inventory accumulated when counterparties trade just before adverse price moves.

## 2. Solution Approach with usecase
1. Run the sample to match seeded orders and reconcile equity.
2. Replay an independent CSV path to check settlement against a hand calculation.
3. Compare strategies on matched paths, select on validation seeds, and stress the locked choice under alternative execution assumptions.

We measure fill participation alongside returns. A strategy can reduce risk simply by withdrawing.

## 3. User Interface Design wherever applicable
The CLI accepts a properties file and overrides. CSV output includes marked and liquidation P&L, cash, inventory, drawdown, volume and one-step markout.

## 4. System Architecture & Technical Approach
A single writer drives price-time matching, execution reservations, the ledger and independent risk controls. Ordered price levels contain FIFO queues. A hash index locates live orders. Cash moves by signed execution notional less fees. Avellaneda–Stoikov shifts the reservation price against inventory in proportion to variance and remaining horizon. Adaptive quotes use sampled order-flow imbalance, microprice and signed aggressive volume to widen the exposed side.

## 5. Invariants, Concurrency & Edge Conditions
Replay deduplication prevents double settlement. The risk gate includes outstanding same-side orders and reserves cash until confirmation. Tests exercise partial fills, delayed cancellation, extreme prices, fee shortfalls, gaps, feed recovery, deterministic replay and financial conservation. Independent simulations can run concurrently.

## 6. Empirical Benchmarks & Performance Metrics
The Windows Java 17 sample built, tested and ran in 34.54 seconds with cached dependencies. All 46 tests passed. Across 12 held-out seeds and six synthetic regimes, 500 steps each, validation-selected AS at half-spread 3 averaged 6,876 tick-lots after liquidation, versus 26 for fixed and 1,872 for adaptive. The paired AS advantage over fixed was 6,850 (95% interval 6,230–7,470). Assumptions included zero fees, a 30-lot limit and 100-tick taker sweep. On 12 fresh seeds with the sweep narrowed to 3 ticks, AS averaged 0.51 at zero fees and −345.26 at a one-tick fee. The winner remains execution-model dependent.

## 7. Trade-Off Analysis & Scalability Limits
At 10,000 steps, ten times the smaller profile, median throughput across seven runs was 130,973 steps/s and the median run's p99 quote time was 2.0 microseconds. Environment and individual runs are in reports/. Session-long order and fill maps grow with message count. Checkpointed sequence watermarks could bound retention once the venue defines replay guarantees. A live capacity claim requires a transport and arrival-rate target.

## 8. AI Assistance Audit Log
OpenAI Codex (GPT-6) developed the implementation, tests and report. An early risk check treated all sells as cash-generating. A fee above the sell price instead creates a debit. The corrected tracker reserves that shortfall and a regression test exercises simultaneous reservations. A separate extreme-inventory regression protects quote rounding. See docs/AI_AUDIT.md.
