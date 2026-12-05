package com.adversax.strategy;

import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EdgePolicyTest {
    private static Quotes quote(EdgePolicy policy, Market m, long inventory) {
        return policy.quote(m, inventory, 0, 0, 0, 0, 0, 0);
    }

    @Test void onlyRetainedPriceAndLeavesReceiveActualQueuePriority() {
        Market m = new Market(0, 96, 104, 100, 100, 0);
        Quotes kept = new EdgePolicy("v2", 0).quote(m, 0, 96, 3, 0, 0, 0, 0);
        Quotes changed = new EdgePolicy("v2-no-queue", 0).quote(m, 0, 96, 3, 0, 0, 0, 0);
        assertEquals(96, kept.bid());
        assertEquals(3, kept.bidSize());
        assertTrue(changed.bid() > kept.bid());
        assertEquals(4, changed.bidSize());
    }

    @Test void feesCanEliminateEveryCandidateAndInventoryCanSuppressOneSide() {
        Market m = new Market(0, 96, 104, 6, 6, 0);
        assertEquals(Quotes.EMPTY, quote(new EdgePolicy("v2", 100), m, 0));
        assertTrue(quote(new EdgePolicy("v2-no-fee", 100), m, 0).bidSize() > 0);
        Quotes longInventory = quote(new EdgePolicy("v2", 0), m, 200);
        assertEquals(0, longInventory.bidSize());
        assertTrue(longInventory.askSize() > 0);
        assertEquals(quote(new EdgePolicy("v2", 0), m, 0).askSize(),
                quote(new EdgePolicy("v2-no-inventory", 0), m, 200).askSize());
    }

    @Test void malformedOrStaleQuotesDoNotFeedPredictors() {
        EdgePolicy x = new EdgePolicy("v2", 0), y = new EdgePolicy("v2", 0);
        Market start = new Market(4, 96, 104, 6, 6, 0);
        assertEquals(quote(x, start, 0), quote(y, start, 0));
        assertEquals(Quotes.EMPTY, quote(x, start, 0));
        assertEquals(Quotes.EMPTY, quote(x, new Market(5, 104, 96, 6, 6, 0), 0));
        assertEquals(Quotes.EMPTY, x.quote(new Market(6, 96, 104, 6, 6, 0), 0, 96, 0, 0, 0, 0, 0));
        Market next = new Market(7, 98, 104, 8, 4, 3);
        assertEquals(quote(x, next, 0), quote(y, next, 0));
        assertThrows(IllegalArgumentException.class, () -> new EdgePolicy("unregistered", 0));
        assertThrows(IllegalArgumentException.class, () -> new EdgePolicy("v2", -1));
    }

    @Test void everyAblationChangesAtLeastOneDecisionOnSharedSyntheticObservations() {
        Set<String> active = new HashSet<>();
        for (String name : EdgePolicy.NAMES) {
            if (name.equals("v2")) continue;
            EdgePolicy full = new EdgePolicy("v2", 1), ablated = new EdgePolicy(name, 1);
            SplittableRandom rng = new SplittableRandom(248);
            long mid = 10_000;
            for (int i = 0; i < 1500; i++) {
                mid += rng.nextInt(-3, 4);
                Market m = new Market(i, mid - rng.nextInt(2, 7), mid + rng.nextInt(2, 7),
                        rng.nextInt(2, 16), rng.nextInt(2, 16), rng.nextLong(-11, 12));
                long inv = rng.nextLong(-30, 31);
                long leaves = rng.nextInt(1, 5);
                Quotes both = full.quote(m, inv, m.bid(), leaves, m.ask(), leaves, 0, 0);
                Quotes partial = ablated.quote(m, inv, m.bid(), leaves, m.ask(), leaves, 0, 0);
                if (!both.equals(partial)) {
                    active.add(name);
                    break;
                }
            }
        }
        assertEquals(EdgePolicy.NAMES.size() - 1, active.size(), active.toString());
    }
}
