# Local matching rules

One thread owns each instrument. The order passed to `submit` is a good-till-cancelled limit order. Submitting a marketable limit and then cancelling any residual simulates an immediate-or-cancel order. The call order establishes arrival time. A bid trades with the cheapest eligible ask, and an ask trades with the most expensive eligible bid. Within a price, the oldest live order trades first. The execution price is always the resting limit. Partial fills retain queue position. Cancel and re-enter assigns new priority and requires a new order ID.

The first same-owner match cancels the aggressor’s remaining quantity. Executions with earlier eligible orders stand. The resting self order and all later orders keep their positions. A caller distinguishes rested quantity from a dropped remainder via `remaining(id)`. The synchronous cancel call acknowledges removal immediately. Callers that model delayed cancellation must leave the order live and reserve its exposure until the scheduled acknowledgement.

Best-level depth counts lots. Zero price and depth indicate an empty side. Prices and quantities are integer ticks and lots. Domain constructors reject invalid orders. The book rejects reused accepted IDs for the entire session, including completed and cancelled orders. Planning checks fill IDs and summed depth before mutating state. An arithmetic rejection consumes no ID.

A sorted tree indexes each side's price levels. Insertion-ordered hash maps maintain FIFO per price and a separate hash index locates any live order. Let L count price levels, F count fills and E count emptied levels. A submission takes expected O((1+E) log L + F) time including resting a remainder. Cancelling takes expected O(1), or O(log L) when removing a level. A top-of-book query takes O(log L). Space is O(live orders + all accepted IDs + F) including the returned executions. Keeping session-wide ID history simplifies correctness and requires session partitioning or persistence for unbounded operation.

The local matching rules are simulation assumptions. Exchange priority, self-trade policy, rejection semantics and timing require confirmation from Yubi.
