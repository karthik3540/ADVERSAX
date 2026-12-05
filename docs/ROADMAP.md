# Milestones and acceptance
| Milestone | Status and evidence |
|---|---|
| Baseline | Complete. Integer finance contracts, FIFO matching, deterministic replay and independent tests. |
| Quantitative strategies | Complete. Fixed, inventory, volatility, AS, flow, adaptive, expected-edge and ten single-component removals. |
| Independent audit | Complete. 576 AS replays reconcile P&L and expose distant fills; signed-flow telemetry corrected. |
| Local competition | Complete. Symmetric order and cancel delays, multiple makers, finite depth, informed flow, protected IOC and a reserved-exposure gateway. |
| Robust selection | Complete. Development and validation selected fixed-width V2; final evidence and negative results are in RESULTS-V2.md. |
| Submission | Engine published. Candidate identity, final freeze and coordinator handoff remain administrative steps. |

The venue-independent QuotePolicy interface supports a future adapter. The simulator and submitted research run without additional organizer information. Future studies can test new independent opponent families and external order tapes with explicit fee, latency and queue observability models.
