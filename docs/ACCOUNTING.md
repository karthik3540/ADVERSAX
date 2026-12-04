# Accounting and risk

## Ledger

The ledger starts flat. Let s be +1 for the account buying and −1 for selling. An execution for q lots at p ticks with a fee f tick-lots per lot changes cash by −spq − fq and inventory by sq. A mark m values equity at cash + inventory × m. Net P&L is equity less initial cash. Mark a long at the bid and a short at the ask for a one-level liquidation estimate. Larger quantities can incur additional depth costs. Fees are assessed separately per owner, including on partially filled orders. With both owners recorded, total cash plus collected fees and total inventory are conserved. There is no lot-based realized P&L method in this ledger.

Arithmetic is checked before updating state. A replay of the same fill is idempotent, while reuse of an execution ID with altered details fails. The cumulative executed amount cannot exceed the original order quantity. IDs and contents are retained for the duration of each run. This trades O(executions + orders) memory for exact replay detection. Ledger operations use expected O(1) time. All values, including intermediate products, must fit signed 64-bit arithmetic.

## Execution

Each order reserves lots immediately upon submission and retains them during pending acknowledgement and cancellation. A buy also reserves its worst-case limit-price notional plus fees. A sell reserves any potential fee in excess of proceeds at its limit. A partial fill reduces both reservations by its executed size at the original limit. The ledger books the actual trade at its execution price. The gateway requires single-writer event processing and exclusive ownership of account updates. Always deliver fills through the tracker when using it. Its maps retain terminal order IDs to prevent their reuse.

A fill can arrive before the order acknowledgement or between a cancellation request and its acknowledgement. For out-of-order execution delivery, the cancel acknowledgement supplies the venue's cumulative executed size. Only canceled units are released. Remaining executed-but-undelivered units stay reserved until their fills settle. The simpler one-argument acknowledgement requires all earlier fills to have been delivered. Conflicting terminal acknowledgements, logical overfills and impossible state changes raise exceptions.

## Independent pretrade checks

Position bounds must hold for the entire interval [q − S, q + B], where B and S are all pending buy and sell lots including the proposed submission. Both endpoints are reachable when opposite-side orders never fill. Subtracting sells from buys would hide this risk. The request also must satisfy quantity, per-order notional and data-age limits. The tracker-aware overload requires enough cash to fund every reserved buy and its fees plus any sell fees exceeding guaranteed proceeds. Short selling is supported subject to the position limit. The local model assumes short-sale proceeds settle immediately and provides no borrow or margin model.

## Defense prompts

- How does reserving buys at the limit handle a fill at a better price? The released reserve covers limit notional and fees, while the actual cash debit uses execution-price notional and fees.
- Why retain a partial reservation after a cancellation is confirmed? Venue-executed lots may be in transit and still change inventory. The reported cumulative fill quantity gives a verifiable upper bound.
- What would change for a restartable adapter? Persist ordered executions, order reservations and high-water marks atomically. Recover from a venue snapshot and replay from an agreed sequence before quoting again.
