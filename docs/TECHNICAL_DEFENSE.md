# ADVERSAX technical defense

Use ticks for prices, lots for signed position, logical steps for time and tick-lots for cash. The hand calculations below use these units. The quoted league results belong to the original V2 evaluation documented at revision `750fb22`. Subsequent experiments have their own cohorts and venue revisions.

## 1. Market making and microstructure

A maker posts limit orders and lets another trader choose whether and when to trade. Buying one lot at 99 and later selling it at 103 earns four gross tick-lots. With a one-tick fee on each execution, two remain. If the second trade never arrives and fair value falls to 96, the first trade alone loses three before its fee. A wide displayed spread has value only when orders execute on economically favorable terms.

**Why quote both sides?** Opposing fills can recycle inventory. The selected policy can withdraw either side when estimated proceeds fail to cover fees, prospective adverse movement and the cost of carrying additional inventory. [Quote decision](../src/main/java/com/adversax/strategy/EdgePolicy.java)

## 2. Price-time priority and partial fills

An incoming buy first accesses the lowest eligible ask. At one price, arrival order determines priority. Suppose A offers two lots at 100, B offers three at 100 and C offers five at 101. An incoming buy of four limited at 101 fills A for two and B for two, all at 100. B's last lot stays ahead of new orders at 100.

**Can B keep priority and restore its original three lots?** The local venue retains only the same price and actual remaining quantity. Restoring three requires a replacement and loses priority. The book uses ordered price levels and an insertion-ordered map at each level. [Matching engine](../src/main/java/com/adversax/exchange/Book.java) · [Tournament regressions](../tests/com/adversax/tournament/TournamentTest.java)

## 3. Cash, inventory and P&L

For signed fill quantity x (buy positive, sell negative), price p and per-lot fee f, cash changes by −xp − |x|f. Position changes by x. Equity at mark m equals cash + position × m. Starting at 1,000, buying three at 100 with fee one leaves 697 cash and three lots. Selling one at 106 leaves 802 cash and two lots. At a mark of 104 the account is worth 1,010. Closing those two lots one tick below mark with a one-tick fee per lot reduces liquidation profit to six.

**Where are realized and unrealized gains recorded?** The ledger tracks exact cash, signed lots and paid fees. Its marked P&L is total equity minus initial cash. Assigning individual gains to acquisition lots would additionally require a cost-basis convention. Replayed execution IDs cannot move balances twice. [Ledger](../src/main/java/com/adversax/portfolio/Account.java) · [Closeout valuation](../src/main/java/com/adversax/tournament/Tournament.java)

## 4. Avellaneda–Stoikov inventory pricing

With per-step price variance v and remaining horizon τ, the variance of wealth attributable to q existing lots is q²vτ under independent price increments. A risk penalty of γq²vτ/2 has marginal cost γqvτ. The reservation price therefore shifts from midpoint S to r = S − qγvτ. The local approximation uses half-width γvτ/2 + log(1 + γ/k)/γ, where k controls exponential decay of arrival intensity with distance. The code estimates v from past midpoint changes and caps τ at 20 steps.

**What happens when the maker is long?** With S=100, q=2, γ=0.05, v=1, τ=10 and k=0.5, the center moves down to 99. The half-width is approximately 2.16, yielding unrounded limits 96.84 and 101.16. Outward rounding gives 96 and 102 before the passive-price check. Long inventory makes a sale easier and another purchase less attractive. Finite FIFO queues, multi-lot fills and fees break the analytical assumptions. [AS implementation](../src/main/java/com/adversax/strategy/ModelStrategy.java) · [Model reference and units](RESEARCH.md)

## 5. Order-flow imbalance and microprice

At bid b, ask a and displayed depths B and A, microprice = (aB + bA)/(B + A). Relative to the midpoint, its shift is half-spread × (B−A)/(B+A). At 99/101 with depths 9/3, the midpoint is 100 and microprice is 100.5. An unchanged bid that grows from six to nine lots while the unchanged ask shrinks from five to three contributes +3 − (−2) = +5 lots of raw order-flow imbalance. A price improvement replaces the old queue with the new more aggressive queue in the sampled calculation.

**Can the implementation identify every cancellation from snapshots?** Several additions, executions and cancellations can offset between snapshots. The code normalizes the observed depth change, bounds it with tanh and smooths it. An execution feed supplies signed traded volume separately. [Signals](../src/main/java/com/adversax/strategy/Signals.java) · [Public snapshots](../src/main/java/com/adversax/strategy/Market.java)

## 6. Toxic order flow and adverse selection

A maker selling at 101 while the reference is 100 earns one tick of immediate edge. If the reference becomes 104, that short lot loses four ticks to movement. Its one-step marked contribution is −3 before fees. The tournament adverse-cost statistic records +4 for that move. It measures the signed effect of the next reference change on newly acquired inventory and excludes the initial spread capture.

**How does the agent avoid hindsight?** The model updates a side-specific adverse-movement estimate using previously observed signed volume and midpoint changes. The private forthcoming move drives the informed trader and is available for ex-post scoring only. Opposite-signed executions in an observation window can offset in net signed volume. [Causal policy](../src/main/java/com/adversax/strategy/EdgePolicy.java) · [Trade and mark ordering](../src/main/java/com/adversax/tournament/Tournament.java)

## 7. Expected edge and fill probability

For each possible marginal lot k, estimate the probability it is reached, then multiply by fair-price edge less fee, expected adverse cost and marginal inventory penalty. For geometric incoming size with mean μ, the modeled reach probability is aggressor frequency × (1−1/μ)^(lots ahead + k−1). For sign s and initial inventory q, the incremental cost from a quadratic penalty λq²/2 is λ(sq+k−½). Summing the marginal values allows later lots to have both lower fill likelihood and higher inventory cost.

**Would a positive gross edge justify four lots?** Suppose one lot has two ticks of fair edge, one of fees, 0.5 of adverse cost and 0.2 of inventory cost. At fill probability 0.25 its expected contribution is 0.075 tick-lots. If the second lot's marginal inventory penalty exceeds 0.5, that lot has negative expected value even though the first lot is desirable. Zero quantity is an admissible action. The probability model is a transparent synthetic-market approximation. [Candidate scoring loop](../src/main/java/com/adversax/strategy/EdgePolicy.java)

## 8. Why dynamic spread was removed

Full V2 searches candidate prices near the visible touch and scores estimated fill probabilities at each one. Deeper queue estimates and the tail of aggressive order sizes are uncertain. Choosing the highest estimated value across more prices can favor a price with an overly optimistic estimate. The validation winner, `v2-no-spread`, fixes prices at a two-tick midpoint half-width and still scores quantity and withdrawal.

**What did the experiment establish?** Validation selected the restricted model before final evaluation. In the historical final cohort the equal-world paired mean advantage over full V2 was +221.54 tick-lots, with 95% bootstrap interval [+72.94, +393.85]. The observed difference is consistent with estimation error. The experiment did not isolate its cause. A new venue or fee structure could reverse the result. [Policy branch](../src/main/java/com/adversax/strategy/EdgePolicy.java) · [Evaluation evidence](RESULTS-V2.md)

## 9. Why the original simulated profits were misleading

One shallow displayed level plus a sweeping taker limit can reward implausibly distant maker quotes. For a reference of 100, suppose the only offers are one lot at 101 and one at 130. A two-lot IOC limited at 200 buys both. If it is limited at 103, the second lot expires. The maker at 130 earns thirty ticks of gross edge only in the first version.

**Did a ledger bug create the AS profit?** Replaying 576 historical runs reconciled fills, balances and terminal liquidation. On the sensitivity cohort, widening the cap from 3 to 100 ticks raised mean liquidation P&L by 7,005.83 tick-lots in the fee-zero setting. Incremental fill edge alone contributed +9,181.78, offset partly by carry, movement and closing costs. An independent defect omitted some refresh trades from public signed volume. AS does not use that signal. [Attribution code](../src/main/java/com/adversax/simulation/LegacyAttribution.java) · [Historical audit](AUDIT-V2.md)

## 10. Risk reservations

An inventory limit L implies q + all outstanding buys ≤ L and q − all outstanding sells ≥ −L. Check the two worst cases separately because one side can fill while the other remains unexecuted. At q=27 with two buy lots outstanding, an additional two-lot buy would reach 31 and breach L=30. Reserve cash using each buy's limit plus fees. For a sell whose fee exceeds its proceeds, reserve the potential shortfall as well.

**Do opposite orders reduce worst-case exposure?** A pending sell can go unfilled. Independent risk therefore counts live and in-flight buys together until the exchange confirms settlement or release. New orders with insufficient available cash or excessive quantity, notional, age or directional exposure fail admission. [Risk controls](../src/main/java/com/adversax/risk/Risk.java) · [Reservation arithmetic](../src/main/java/com/adversax/execution/OrderTracker.java)

## 11. Cancellation and fill races

A request to cancel a four-lot bid may be followed by a two-lot fill before cancellation is acknowledged. At that point inventory has increased by two and two live lots remain reserved. If the acknowledgment arrives first and reports two cumulative executed lots, the tracker releases the two cancelled lots and keeps exposure for the two missing fill notifications. When those fills arrive, the account books them exactly once.

**Which event releases risk?** An execution consumes that part of the reservation. A definitive rejection or exchange cancellation acknowledgment releases the unused part. Same-step submissions and cancellations follow arrival order after the common decision barrier. The regression swaps bidder and withdrawing-maker seats to verify both lottery outcomes. [Order states](../src/main/java/com/adversax/execution/OrderTracker.java) · [Race tests](../tests/com/adversax/tournament/TournamentTest.java)

## 12. Experimental design

The historical V2 study used 18 development worlds to screen candidates, 24 new validation worlds to choose one winner, and 40 untouched worlds to assess it. A world fixes exogenous events, delays, costs and opponent roster. Rotate the tested policy through each seat. Compare on paired worlds, because ten seat-runs sharing one market draw add less independent information than ten independently drawn worlds.

**How can one world affect a confidence interval?** If the selected policy beats fixed by 10, 20, 30 and 40 in a four-seat world, that world contributes one paired difference of 25. The bootstrap resamples those world-level differences. Accounting for participation, downside and league placing helps prevent a policy from scoring highly just by rarely trading. [Experiment code](../src/main/java/com/adversax/benchmark/LeagueEvaluation.java) · [Locked protocol](SELECTION.md)

## 13. Reading ablations

In the original 40-world evaluation, removing toxicity reduced mean P&L by 365.96 tick-lots, with paired interval [−553.94, −197.11]. Removing fee awareness reduced mean P&L by 99.98 [−172.40, −31.76]. Removing dynamic size changed mean P&L by −1.57 [−50.21, +50.96]. All numbers compare the removal with full V2, holding the world and focal seat constant.

**Can we remove every term whose interval contains zero?** The intervals allow both gains and losses. Removing several terms together can change fills, inventory and later decisions, so individual changes need not add. The ten diagnostic comparisons also inflate the chance of finding a large difference by chance. [Ablation switches](../src/main/java/com/adversax/strategy/EdgePolicy.java) · [Paired final differences](../reports/v2/league/paired-final.csv)

## 14. Time and space complexity

Let L count occupied price levels, F fills, E levels emptied and N live orders. A submission takes expected O((1+E) log L + F) time. Cancelling by ID normally takes expected O(1), plus O(log L) if the level disappears. Computing visible queue ahead visits all better levels and earlier peers on the current level. The book uses O(N + accepted IDs) retained space, and a match returns up to O(F) executions.

**Is strategy work constant?** The local candidate-price and four-lot size grids have fixed bounds. With K prices and maximum size Q treated as variables, recomputing the sum for every candidate size costs O(KQ²). Feature updates have fixed storage. The venue's exact queue lookup and unbounded session ID history scale independently of the quote optimizer. [Book traversal](../src/main/java/com/adversax/exchange/Book.java) · [Candidate loops](../src/main/java/com/adversax/strategy/EdgePolicy.java)

## 15. Concurrency and determinism

One writer owns the book, message queue, portfolio reservations and each strategy instance per simulated world. It first captures all participants' choices against the same snapshot. A separate seeded lottery then orders tied arrivals. The simulation's logical time and exogenous stream make reruns reproducible even though strategies alter subsequent fills.

**Why avoid one thread per maker?** If OS scheduling determined arrival priority, identical inputs could alter the winner of the last lot at a price. Two independent worlds can run on different workers if they share no mutable policy state, keep seed assignment fixed and combine outputs in deterministic order. [Exchange event loop](../src/main/java/com/adversax/tournament/Tournament.java) · [Replay and observation tests](../tests/com/adversax/tournament/TournamentTest.java)

## 16. Scaling limits

The historical five-maker profile measured a median 43,792 steps/s at 300 steps and 82,224 at 3,000 steps. A step includes all five decisions and their exchange work. Longer runs amortize startup and warmup effects. Those two measurements change path length, not order-book depth or the number of simultaneous senders.

**What would you test under 10× load?** Increase live orders at the same best price and vary occupied better levels separately, then sample queue lookup time, allocations and GC. A cumulative-volume index could speed up queue queries at the cost of maintaining it on every insertion, fill and cancellation. Long sessions also retain accepted order IDs, order states and fill IDs. Pruning needs an exchange replay watermark and duplicate-handling policy. [Benchmark harness](../src/main/java/com/adversax/benchmark/LeagueProfile.java) · [Observed timings](../reports/v2/timing.csv)

## 17. Tournament integration limits

QuotePolicy consumes an observable book, own inventory, working orders and queue measurements. A real adapter needs the official instrument units, snapshot/delta sequence rules, matching and self-trade policy, rate and capital limits, fee schedule, latency semantics, liquidation and scoring. The synthetic closeout consumes a separate hypothetical ladder per seat. With depth two and five lots to close, impact is 2×1 + 2×2 + 1×3 = 9 tick-lots before fees. A shared closing auction could produce a different price.

**What if the feed gives only aggregated depth?** Exact lots ahead at one's price generally cannot be reconstructed from snapshots alone. Supply a documented conservative queue estimate or disable queue-dependent behavior, then evaluate on fresh held-out inputs. On a sequence gap, invalidate the stale book and require a fresh snapshot. Confirm the venue's identity, replay and cumulative-fill conventions before using settlement callbacks. The league rank and synthetic P&L measure local performance; the organizer supplies the tournament ranking rule. [Policy interface](../src/main/java/com/adversax/tournament/QuotePolicy.java) · [Feed recovery](../src/main/java/com/adversax/adapter/MarketFeed.java) · [Local execution assumptions](TOURNAMENT.md)
