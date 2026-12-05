package com.adversax.tournament;

/** Experimental venue parameters. Position and order caps are 30 and 4 lots for every seat. */
public record Rules(long seed, int steps, int fee, int submitDelay, int cancelDelay,
                    int depth, int sweep, int volatility, int informedPct) {
    public Rules {
        if (steps < 1 || steps > 1_000_000 || fee < 0 || fee > 100
                || submitDelay < 0 || submitDelay > 100 || cancelDelay < 0 || cancelDelay > 100
                || depth < 1 || depth > 100 || sweep < 1 || sweep > 100
                || volatility < 0 || volatility > 50 || informedPct < 0 || informedPct > 100)
            throw new IllegalArgumentException("unsupported tournament rules");
    }
}
