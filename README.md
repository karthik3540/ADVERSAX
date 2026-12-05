# ADVERSAX
A deterministic Java 17 market-making simulator for Yubi Problem 3. It matches actual limit orders, settles fills in integer tick-lots and compares quoting policies on shared seeded market paths.

## Build, test and run the sample
From the repository root with a Java 17 JDK installed, run **`.\run.cmd`** on Windows or **`./run.sh`** on macOS/Linux. The command uses the pinned Maven wrapper, runs the tests, builds the executable JAR and processes config/sample.properties. First use requires network access for Maven and JUnit. The simulator takes no API keys.

| Task | Command from repository root |
|---|---|
| All tests and executable JAR | `./mvnw clean verify` (Windows: `.\mvnw.cmd clean verify`) |
| Replay the default sample | `java -jar target/adversax-1.0.0.jar config/sample.properties` |
| Exercise adverse selection, fees and cancellation latency | `java -jar target/adversax-1.0.0.jar config/sample.properties scenario=toxic strategy=adaptive fee=1 latency=2 seed=73` |
| Run the experiment suite | `java -cp target/adversax-1.0.0.jar com.adversax.benchmark.Evaluation` |
| Build container / run sample | `docker build -t adversax .` then `docker run --rm adversax` |

The CLI reads properties files and key=value overrides from left to right. The sample file lists every supported key. Strategies are fixed, inventory, volatility, as, flow, adaptive and three ablation variants. Scenarios are normal, toxic, shock, thin, latency and competitive. The sample uses two-sided fixed quotes, 2,000 steps, seed 42, a 30-lot position cap and zero fees. A negative P&L is a valid outcome.

## Execution flow
Seeded background depth and marketable orders → price-time book → public observations → strategy → independent risk and order tracker → matching and settlement → equity, drawdown and terminal liquidation. A strategy can affect fill and queue outcomes on its own path. It cannot read the next trade.

## Reading the CSV
Prices are ticks, quantities are lots and amounts are tick-lots. `pnl` marks the final position at the reference. `liquidationPnl` also charges the terminal spread and exit fee. `drawdown` is the worst peak-to-trough marked-equity loss. `spreadCapture` sums signed execution edge versus the contemporaneous reference, and `signedMarkout` sums signed execution edge versus the next reference. Divide either by filled lots for a per-lot figure. Divide filled lots by submitted lots for lot fill rate. Quoted steps count intervals with at least one resting side before incoming aggressive flow.

## Measured result
On 72 held-out runs per model, the validation-selected Avellaneda–Stoikov policy averaged 6,876 tick-lots after liquidation. Execution assumptions dominate this result. On the same fresh stress paths, reducing the taker sweep from 100 to 3 ticks cut its mean from 7,006 to 0.51. Adding a fee of one tick-lot per executed lot brought that mean to −345. With the 3-tick sweep and zero fees, adaptive averaged +155. The venue's depth, fees and fill behavior are needed to select a tournament policy.

Inspect the [held-out results](reports/heldout.csv), [execution sensitivity](reports/execution-sensitivity.csv) and [hand-worked replay](docs/REPLAY.md). Run `./scripts/evaluate.ps1` in PowerShell to reproduce the full suite into target/evaluation. The [submission checklist](docs/CHECKLIST.md) lists the candidate fields and freeze steps.

## Design, evidence and submission
Start with [architecture](docs/ARCHITECTURE.md), [contracts](docs/CONTRACTS.md), [accounting](docs/ACCOUNTING.md) and [matching](docs/MATCHING.md). [Research notes](docs/RESEARCH.md) cover equations and model limits. [Evaluation](docs/EVALUATION.md) describes model selection. [Venue assumptions](docs/ASSUMPTIONS.md) and the [roadmap](docs/ROADMAP.md) identify what is needed before connecting to the tournament. [SUBMISSION.md](SUBMISSION.md) is a draft for the candidate to finalize. The [AI audit](docs/AI_AUDIT.md) records observed defects and fixes.
