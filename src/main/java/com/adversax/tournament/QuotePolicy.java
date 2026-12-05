package com.adversax.tournament;

import com.adversax.strategy.Market;
import com.adversax.strategy.Quotes;

/** Exchange-neutral public decision surface. One instance per seat, visible book quantities in lots. */
@FunctionalInterface
public interface QuotePolicy {
    Quotes quote(Market market, long inventory, long bid, long bidLeaves, long ask, long askLeaves,
                 long bidAhead, long askAhead);
}
