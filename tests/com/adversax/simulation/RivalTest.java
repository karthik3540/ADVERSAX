package com.adversax.simulation;

import com.adversax.domain.Fill;
import com.adversax.domain.Order;
import com.adversax.domain.Side;
import com.adversax.strategy.Market;
import com.adversax.strategy.Quotes;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RivalTest {
    private static Market at(long step, long midpoint) {
        return new Market(step, midpoint - 5, midpoint + 5, 4, 4, 0);
    }

    @Test void deterministicPoolIgnoresCandidateHalfSpreadAndModel() {
        Set<Quotes> observed = new HashSet<>();
        for (int seed = 0; seed < 30; seed++) {
            Config left = Config.sample().withRun(seed, 100, "competitive", "fixed", 1);
            Config right = Config.sample().withRun(seed, 100, "competitive", "adaptive", 5);
            Quotes rival = new Rival(left).quote(at(0, 100));
            assertEquals(rival, new Rival(right).quote(at(0, 100)));
            observed.add(rival);
        }
        assertTrue(observed.size() > 1);
    }

    @Test void reservationsAreIndependentAndRemainBoundAfterPartialFill() {
        Rival rival = new Rival(new Config(1, 100, "competitive", "fixed", 2, 4, 4, 1_000, 1, 0, 100));
        Order buy = new Order(1, "rival", Side.BUY, 98, 4);
        Order other = new Order(2, "adversax", Side.SELL, 98, 2);
        assertFalse(rival.submit(buy, 0));
        rival.quote(at(0, 100));
        assertFalse(rival.submit(other, 0));
        assertFalse(rival.submit(buy, 1));
        assertTrue(rival.submit(buy, 0));
        Fill partial = new Fill(1, buy, other, 98, 2);
        rival.settle(partial);
        rival.settle(partial);
        Order another = new Order(3, "rival", Side.BUY, 98, 2);
        assertFalse(rival.submit(another, 0));
        rival.cancel(1);
        assertTrue(rival.submit(another, 0));
    }

    @Test void liquidationLossHaltsOnlyRivalNewOrders() {
        Rival rival = new Rival(new Config(5, 50, "competitive", "as", 2, 4, 4, 1_000, 0, 0, 20));
        rival.quote(at(0, 100));
        Order bid = new Order(1, "rival", Side.BUY, 99, 4);
        assertTrue(rival.submit(bid, 0));
        rival.settle(new Fill(1, bid, new Order(2, "trader", Side.SELL, 99, 4), 99, 4));
        assertEquals(new Quotes(0, 0, 0, 0), rival.quote(at(1, 75)));
        assertFalse(rival.submit(new Order(3, "rival", Side.SELL, 76, 4), 1));
    }
}
