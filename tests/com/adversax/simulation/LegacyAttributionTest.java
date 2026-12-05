package com.adversax.simulation;

import org.junit.jupiter.api.Test;
import com.adversax.strategy.Market;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LegacyAttributionTest {
    private static Tape.Interval interval(int size, int move, boolean connected) {
        return new Tape.Interval(4,4,8,8,size,move,connected,1);
    }

    @Test void handSettlementSeparatesExecutionEdgeFromTwoKindsOfInventoryMovement() {
        Config c = new Config(42,3,"normal","fixed",2,4,30,1_000_000,1,0,10000,3);
        var obs = new LegacyAttribution(c);
        var path = List.of(interval(3,1,true),interval(-2,0,true),interval(1,2,false));
        var result = Simulation.audit(c, path::get, obs);
        var bucket = obs.buckets.get(0);
        assertEquals(10, bucket.edge);
        assertEquals(-3, bucket.newFillMove);
        assertEquals(-2, bucket.carry);
        assertEquals(5, bucket.fees);
        assertEquals(5, bucket.exit);
        assertEquals(-5, result.liquidationPnl());
        assertEquals(Simulation.replay(c, path::get), result);
    }

    @Test void signedTapeIncludesMarketableRefreshAndIocExecutions() {
        Config c = new Config(42,3,"normal","fixed",2,4,30,1_000_000,0,2,10_000,100);
        var path = List.of(interval(-1,40,true),interval(-1,0,true),interval(1,0,true));
        var obs = new LegacyAttribution(c);
        Simulation.audit(c, path::get, obs);
        // Step 1 liquidity provider bought four old offers before the IOC sold one lot.
        assertEquals(3, obs.lastMarket.signedVolume());
        assertEquals(4, obs.buckets.stream().mapToLong(b -> b.refreshLots).sum());
    }

    @Test void modifyingCurrentUnpublishedFlowAndPriceMoveCannotChangeTheCurrentQuote() {
        Config c = new Config(42,2,"normal","as",3,4,30,1_000_000,0,0,10_000,100);
        var prefix = interval(2,1,true);
        var a = new LegacyAttribution(c);
        var b = new LegacyAttribution(c);
        Simulation.audit(c, List.of(prefix,interval(11,59,true))::get, a);
        Simulation.audit(c, List.of(prefix,interval(-11,-59,true))::get, b);
        assertEquals(a.lastMarket, b.lastMarket);
        assertEquals(a.lastDecision, b.lastDecision);
    }

    @Test void delayedOrdersMayExecuteAgainstBackgroundOutsideIocSweep() {
        var c = new Config(42,3,"normal","fixed",2,4,30,1_000_000,0,2,10_000,3);
        var path = List.of(interval(-1,40,true),interval(-1,0,true),interval(1,0,true));
        var a = new LegacyAttribution(c);
        Simulation.audit(c, path::get, a);
        var far = a.buckets.stream().filter(b -> b.upper == 100).findFirst().orElseThrow();
        assertEquals(4, far.lots);
        assertEquals(4, far.refreshLots);
        assertTrue(far.edge < 0);
    }

    @Test void priceTimePriorityCanGiveEitherMakerTheSameScarceLot() {
        // Select a deterministic rival posting the same first offer as the focal fixed strategy.
        for (int seed = 0; seed < 100; seed++) {
            var c = new Config(seed,1,"competitive","fixed",2,4,30,1_000_000,0,0,10_000,3);
            var rival = new Rival(c).quote(new Market(0,9996,10004,8,8,0));
            if (rival.ask() != 10002 || rival.askSize() == 0) continue;
            var rivalFirst = new Tape.Interval(4,4,8,8,1,0,true,2);
            var focalFirst = new Tape.Interval(4,4,8,8,1,0,true,1);
            assertEquals(0, Simulation.replay(c, step -> rivalFirst).filledLots());
            assertEquals(1, Simulation.replay(c, step -> focalFirst).filledLots());
            return;
        }
        fail("no admissible shared-price rival in fixture seed range");
    }
}
