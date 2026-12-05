# Pricing and adverse selection

## Observations and units

Every decision receives one completed top-of-book snapshot, previously observed signed trade volume, and current signed inventory. Mid-price is measured in ticks per lot, the time unit is a simulator step, and one model inventory unit is one lot. Prices and balances remain integers. Fractional mid-prices and model adjustments exist only during quoting. Bid rounds down and ask rounds up. Prices stay passive with respect to the observed opposite best. Invalid, empty, crossed or non-increasing snapshots suppress both orders. A model instance belongs to one market run. Each decision costs constant time and keeps constant feature state.

## Pricing models

* **fixed** quotes the midpoint plus or minus the configured half-spread, in equal quantities.
* **inventory** lowers both prices when long and raises them when short. The center shift in ticks is `-halfSpread × clamp(inventory / (4 × size), -2, 2)`. The clip prevents an extreme holding from moving the quote without bound.
* **volatility** adds one estimated standard deviation to the fixed half-spread. Across observations separated by d steps, per-step variance uses squared midpoint change divided by d, exponentially weighted with old-state weight `0.9^d`. The initial estimate is 0.25 ticks squared per step.
* **as** uses the approximate finite-horizon solution from Avellaneda and Stoikov, equations 29–30. For midpoint S, inventory q, variance v, time remaining τ, risk aversion γ, and fill-intensity decay k, the center is `S − qγvτ`. Half-width is `γvτ/2 + log(1+γ/k)/γ`. Brownian price changes, exponential utility, unit fills and independent Poisson arrivals with intensity decreasing as `exp(−k × distance)` motivate these equations. The local variant uses γ = 0.05 per tick of one-lot wealth, k = 1/halfSpread per tick, and τ = min(20, remaining run steps). A short rolling horizon limits sensitivity to an arbitrary simulation duration. Larger order sizes reuse the per-lot prices. Multi-lot fills, queue priority and variable fees break the analytical model’s assumptions. [Avellaneda and Stoikov (2008)](https://math.nyu.edu/inmemoriam/avellaneda/HighFrequencyTrading.pdf)

## Flow and adverse selection

For consecutive top-of-book observations, a bid improvement contributes the new quantity, a deterioration contributes minus the previous quantity, and an unchanged price contributes its quantity change. Apply the same rule to negated ask prices and subtract the ask-side contribution. Divide by total displayed top depth, bound with tanh, and weight old and new signals equally. This estimates a sampled order-flow imbalance (OFI). Within-step cancellations, additions and executions can offset completely between observations. The source paper’s event-level empirical estimates cannot establish profitability in this simulator. [Cont, Kukanov and Stoikov (2014)](https://arxiv.org/abs/1011.6402)

Depth imbalance I is (bidDepth − askDepth)/(bidDepth + askDepth). The size-weighted midpoint’s offset from the midpoint is half the observed spread times I. **flow** shifts fair value by half that offset plus the smoothed OFI times configured half-spread, capped at twice the half-spread in either direction.

**adaptive** adds the inventory shift to flow-adjusted fair value. It widens the half-spread by the known per-lot fee plus one quarter of estimated volatility. Its signed pressure is 50% smoothed aggressive volume, 35% smoothed OFI and 15% current depth imbalance. Aggressive volume is tanh(2 × prior signed volume / total top depth), smoothed with equal previous and current weights. When pressure is positive, selling faces greater modeled adverse-selection risk. Ask distance increases by 3 × pressure × half-spread. Negative pressure increases bid distance symmetrically. Pressure beyond a quarter in magnitude also reduces exposed-side size. A growing position reduces the size on the side that adds inventory. Both reductions retain at least one lot before risk checks. Weights are transparent hypotheses. There is no learned or calibrated probability of fill behind them.

**no-toxicity** disables pressure-based widening and sizing while preserving flow fair value. **no-volatility** removes volatility-based widening. **no-inventory** removes inventory skew and position-dependent sizing. The paired variants isolate each intervention under the same flow path, fee, size and half-spread. The simulator’s parameter search uses only development and validation observations for choices. Held-out outcomes measure the locked choice.

## Defense and transfer limits

* Why separate mid-price, microprice and the reservation price? Mid-price marks the quoted market, depth shifts the near-term price estimate, and inventory changes what the agent can afford to quote.
* Why can a cash-positive strategy lose on liquidation? Early sale proceeds coexist with a short liability. Only equity after cover costs measures economic gain.
* Why can a tighter spread lose despite more fills? Executions conditional on a coming price move may transfer more value to informed flow than the spread earned. Report future markouts as offline labels.
* Why a single-writer feed? Ordered observations give deterministic EWMA updates with no locks. Latency, queue position and execution rules change fill economics even when strategy computations are identical. ABIDES illustrates an exchange-agent design with per-link latency; its simulations and performance results belong to its own implementation. [Byrd, Hybinette and Balch (2019)](https://arxiv.org/abs/1904.12066)
* What should be measured once venue specifications arrive? Use observed queue movement, fees, fill odds and signed horizon markouts to evaluate or replace the heuristic pressure weights. The local grid measures simulation-specific sensitivity. Tournament ranking requires tournament data and actual rivals.
