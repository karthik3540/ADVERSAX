# Milestones and acceptance
| Milestone | Acceptance evidence |
|---|---|
| Runnable baseline | Java 17 compilation, fixed-spread run, finance identities, deterministic replay and measured one-command execution. |
| Quantitative engine | Inventory, volatility, Avellaneda–Stoikov and flow policies use the same observed state. Tests check sign, monotonicity and numerical boundaries. |
| Adversarial resilience | Exercise delayed cancellation, duplicate fills, stale data, gaps, persistent buying/selling, jumps, thin depth and tight competition. |
| Local competition | Tune on development seeds, select on validation, keep held-out results separate, publish ablations and runtime measurements. |
| Venue and submission | Obtain actual event schema and scoring; replay venue fixtures; calibrate latency, impact, fees and closing depth; fill candidate details; freeze by confirmed cutoff. |

### Remaining external acceptance criteria
Replay the venue's example session against the adapter, including disconnect and reconciliation. Validate cash and position against the venue statement. Confirm quote obligations and scoring with the organizer before selecting a tournament policy. The single simulator can share misspecification across all seeds; a fresh generator, real tapes and live opposing agents are stronger tests.
