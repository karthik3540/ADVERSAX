# ADVERSAX

Java 17 implementation of Yubi Problem 3, adversarial market making. The sample runs five makers in one price-time book with fees, partial fills, delayed submissions and cancellations. The selected maker, **v2-no-spread**, quotes at a two-tick half-spread and uses expected edge to choose size or withdraw each side. The full V2 policy also searches quote prices.

## Build, test and run

From the project root with JDK 17, run **`.\run.cmd`** on Windows or **`./run.sh`** on Linux/macOS. The Maven wrapper verifies dependencies, runs 74 tests, builds the JAR and executes [the sample](config/tournament.properties). First use requires internet access for pinned dependencies. From an anonymous clean Windows checkout at 18a1a98 this took 39.62 seconds with empty Maven distribution and dependency caches, then 7.37 seconds with warm caches. Both runs emitted identical standings. Network speed affects first use. GitHub Actions also builds and runs the digest-pinned non-root Docker image.

| Task | Command |
|---|---|
| Build the image and run the sample | `docker build -t adversax . && docker run --rm adversax` |
| Change market conditions or makers | `java -jar target/adversax-1.0.0.jar tournament config/tournament.properties fee=2 sweep=3 submitDelay=3 cancelDelay=4 makers=v2-no-spread,v2,fixed,as` |
| Reproduce development, validation, final trials and ten ablations | `java -Xms256m -Xmx768m -cp target/adversax-1.0.0.jar com.adversax.benchmark.LeagueEvaluation target/league` |
| Reproduce 576 historical AS attribution runs | `java -cp target/adversax-1.0.0.jar com.adversax.simulation.LegacyAudit target/legacy-attribution.csv` |
| Measure tournament throughput | `java -Xms256m -Xmx768m -cp target/adversax-1.0.0.jar com.adversax.benchmark.LeagueProfile` |
| Replay the original sample | `java -jar target/adversax-1.0.0.jar config/sample.properties` |
| Check hand-worked settlement | `java -cp target/adversax-1.0.0.jar com.adversax.simulation.Replay config/hand-settlement.csv` |

Full snapshots and previous signed flow feed the policy. The execution manager reserves worst-case exposure, the exchange orders messages by due time and sequence, and the ledger settles fills in integer tick-lots. The sample emits one row per maker with net liquidation P&L, rank, drawdown, fills, fees and risk checks. Larger losses print as negative values.

## What the experiments found

At the preserved reference revision 750fb22, across 40 untouched worlds and 206 rotated seat-runs per candidate, the validation selection averaged **+9.02 tick-lots**, with a median of **−37**. It ranked first in **68/206** seat-runs and traded in all 206. Full V2 averaged **−207.80** and fixed-spread averaged **−442.22**. Thin, highly informed markets cost the selected policy **388.84 tick-lots** per seat-run on average. Both the downside and the individual ablations are part of the model decision. [Results and defense notes](docs/RESULTS-V2.md) · [All seat-level trials](reports/v2/league/seat-trials.csv)

The original Avellaneda–Stoikov result depended on distant fills after nearby depth ran out. On matched paths, moving the IOC limit from 3 to 100 ticks added 9,181.78 tick-lots of execution edge per run before inventory movement and closing costs. The original reports remain under reports/ and at revision bfed16d. [Forensic audit](docs/AUDIT-V2.md)

The fresh safeguard study kept the incumbent. On thin-informed confirmation worlds the optional overlay gained 23.45 tick-lots on average, with a paired 95% interval from -19.08 to +77.59. [Study and reproduction commands](docs/THIN-GUARD-RESULTS.md)

## Engineering and submission

[Technical defense guide](docs/TECHNICAL_DEFENSE.md) | [Final source audit](docs/FINAL-AUDIT.md) | [Reviewer and handoff checklist](docs/CHECKLIST.md)

[Exchange rules and adapter contract](docs/TOURNAMENT.md) · [Expected-edge model](docs/V2.md) · [Selection protocol](docs/SELECTION.md) · [Accounting and risk](docs/ACCOUNTING.md) · [FIFO matching](docs/MATCHING.md) · [AI audit](docs/AI_AUDIT.md) · [Submission report](SUBMISSION.md) · [Handoff checklist](docs/CHECKLIST.md)

All exchange and closing rules are local assumptions. The project runs independently of unpublished venue specifications.
