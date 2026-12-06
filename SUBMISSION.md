# Problem 3 — Adversarial Market-Making Agent

Candidate Name: [full name]

Institution & Roll Identifier: [college] | [roll number]

GitHub Repository Link: https://github.com/karthik3540/ADVERSAX

Target Commit Hash: [supply the frozen SHA in the external handoff after the last approved commit]

## 1. Problem Definition
Supply two-sided liquidity while informed takers can select stale quotes. The objective is positive net liquidation P&L with controlled downside and sufficient trading participation under uncertain execution conditions.

## 2. Solution Approach with usecase
1. Run the sample to compare five makers in one market with common fees and delays.
2. Reconcile fills to cash and inventory, then value residual exposure on a finite-depth closing schedule.
3. Rotate the focal maker through every seat. Screen on development, lock one strategy on validation and disclose all final outcomes. Selection combines profitability, downside, rank, adverse cost, drawdown and exposure with participation and risk gates.

## 3. User Interface Design wherever applicable
A properties file configures participants, fees, depth, taker limits, informed flow, volatility and both message delays. The CLI emits CSV standings. On Windows run `.\run.cmd`; on Linux run `./run.sh`.

## 4. System Architecture & Technical Approach
A single-writer venue separates the public decision surface, independent risk gate, lifecycle tracker, price-time book and fixed-point ledger. V2 scores each marginal lot by estimated execution probability times fair-value edge after fees, adverse selection and incremental inventory cost. Estimates use microprice, sampled order-flow imbalance, past aggressive volume and visible queue position. The selected variant fixes target half-spread at two ticks and adapts size and participation. Restricting price search reduces dependence on uncertain fill estimates at distant prices.

## 5. Invariants, Concurrency & Edge Conditions
Every maker receives the same public snapshot before a seeded arrival lottery. Price and FIFO determine actual fills. Submissions and pending cancels reserve exposure. Duplicate fills are idempotent. Closing expires remaining reservations. The 74 tests cover overflow, fee shortfall, stale data, queue loss on resizing, cancel/fill races, hand-computed settlement and deterministic replay. Worlds can run independently.

## 6. Empirical Benchmarks & Performance Metrics
Historical attribution reconciled 576 AS runs. Widening taker limits from 3 to 100 ticks added 9,182 tick-lots of gross fill edge per matched run, explaining the apparent advantage of very distant quotes. Original results remain available.

The published 750fb22 evaluation used 18 development, 24 validation and 40 final worlds, each with 300 steps and four to six makers. In 206 final rotated seat-runs the selected policy averaged +9.02 net tick-lots, median −37, worst-fifth mean −614.38, first place 68 times, peak position 21 lots and zero risk breaches. Thin, highly informed markets averaged −388.84. Against full V2, the equal-world paired improvement was +221.54 [72.94, 393.85], a 95% bootstrap interval. In a separate prespecified safeguard experiment the thin-market validation advantage was uncertain. Confirmation gained 23.45 [?19.08, 77.59] tick-lots while retaining 97% of volume. The incumbent remains selected.

## 7. Trade-Off Analysis & Scalability Limits
A map of price levels and indexed FIFO orders simplifies conservation and replay. Exact queue position scans better levels and older same-price orders. Session-wide execution history grows with message count. At ten times the profile length, 3,000 steps, five-maker throughput had a median of 82,224 steps/s over seven runs on Windows, Temurin 17.0.11, 12 logical processors and a 768 MB maximum heap. Prefix depth aggregates and durable sequence checkpoints could reduce queue-query and retention costs. The clean Windows sample built, tested and ran in 39.62 seconds with empty Maven caches and 7.37 seconds on repeat.

## 8. AI Assistance Audit Log
OpenAI Codex (GPT-6) implemented and audited the engine. The initial signed-volume feature omitted aggressive background refresh fills. An independent trade trace exposed the discrepancy; both engines now account for these trades. Another regression test ensures resizing a partially filled order loses FIFO priority. Further examples and tests appear in docs/AI_AUDIT.md.
