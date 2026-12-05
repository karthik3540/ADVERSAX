# Engineering decisions
* **Java 17 with no runtime libraries.** Primitive prices and single-threaded event ordering keep the simulator inspectable. Maven and JUnit handle reproducible builds and automated checks.
* **Exact money, approximate forecasts.** Use long tick-lots for settlement, checked arithmetic at domain boundaries and bounded run parameters. Use floating point for causal feature estimates and explicitly project decisions onto valid ticks.
* **Quote lifecycle before strategy complexity.** Model open exposure through cancel confirmation. A risk rejection leaves cash and the resting book unchanged.
* **Precompute exogenous randomness independently.** Each step advances the tape once. Strategies may alter executions and subsequent observed volume, but cannot change future random draws.
* **Report separate metrics.** Spread capture, markout, participation, liquidation-adjusted return and drawdown answer different questions. Benchmark timing uses a separate callback so wall-clock jitter never controls decisions.
