# Architecture and technical defense
The default sample runs the multi-maker venue specified in [TOURNAMENT.md](TOURNAMENT.md). It applies the same gateway, delays, public information and closing convention to all seats. The sequence below describes the retained legacy simulator used for historical attribution and hand replay.
A single writer owns each simulated instrument. One call to Simulation.run creates a fresh book, account, tracker, risk gate, tape and strategy. Independent seeds can run on separate workers. Within an instrument, sequencing determines queue priority and callback order, so parallel writes would change the result.

1. Advance the deterministic tape, acknowledge due cancels and replenish background depth.
2. Feed public top-of-book observations and previous aggressive volume to the quoting policy. The tape samples the upcoming flow and reference move privately. The policy has no reference to the tape.
3. Check passive prices and worst-case exposure. Reserve accepted orders, submit to the venue and acknowledge. Rotate quotes only after cancellation takes effect.
4. Match incoming flow. A single fill identifies both participants and the maker price. The execution tracker applies its owner's side exactly once, including any fee, and releases filled reserves.
5. Mark equity, record post-fill markouts and drawdown, and disable new quotes when the loss limit is reached. The terminal mark and liquidation estimate remain separate output fields.

The book uses ordered price levels and insertion-ordered maps, with direct order-ID lookup. See MATCHING.md for bounds. The account uses checked integer arithmetic. Strategies use doubles for estimates and project quotes onto ticks. See ACCOUNTING.md and RESEARCH.md for examples and mathematical assumptions.

### Defense questions
*How can a compliant order breach a position limit?* Checking just the current inventory ignores other live buys. Admit a buy only if inventory plus every outstanding buy plus the proposed size stays below the long limit. Check sells independently.
*Why can an apparent spread capture lose money?* A passive fill changes inventory just before the reference can move against it. Signed next-mark edge and liquidation-adjusted P&L reveal different parts of that loss.
*Where is the strategy blind?* It sees summarized public depth and past signed volume at decision times. It cannot inspect the next taker, next reference move, other participants' account balances or experiment labels.
*What changes at ten times the load?* Session-long ID and execution histories grow with messages. Finite-depth lookup cost grows more slowly. Profile allocation and GC before changing structures. A venue sequence watermark plus durable checkpoints could bound history once replay semantics are known.
