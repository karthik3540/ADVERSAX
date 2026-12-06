package com.adversax.strategy;

import com.adversax.domain.Side;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ThinGuardTest {
    private static Market at(int step, long mid, int depth) {
        return new Market(step, mid - 5, mid + 5, depth, depth, 0);
    }
    private static Quotes quote(ThinGuard g, Market m) { return g.quote(m,1,0,0,0,0,0,0); }

    @Test void actualAdverseBuysMatureOnlyAfterTwoSeparateLaterObservations() {
        var guard = new ThinGuard(0,1);
        var baseline = new ThinGuard(0,1);
        for (int i=0;i<2;i++) {
            Market m = at(i,110-5*i,2);
            guard.onFill(i,Side.BUY,108-5*i,2);
            assertEquals(quote(baseline,m), quote(guard,m));
        }
        Market current = at(2,100,2);
        Quotes normal = quote(baseline,current), protectedQuote = quote(guard,current);
        assertTrue(normal.bidSize() > 1);
        assertEquals(1, protectedQuote.bidSize());
        assertEquals(normal.bid(), protectedQuote.bid());
        assertEquals(normal.askSize(), protectedQuote.askSize());
        assertEquals(normal, quoteBaselinePrefix(2));
        Market deep = at(3,95,15);
        assertEquals(quote(baseline,deep), quote(guard,deep));
    }

    private static Quotes quoteBaselinePrefix(int last) {
        var base = new EdgePolicy("v2-no-spread",0);
        Quotes result = Quotes.EMPTY;
        for (int i=0;i<=last;i++) result = base.quote(at(i,110-5*i,2),1,0,0,0,0,0,0);
        return result;
    }

    @Test void invalidFillAndConfigurationFailWithoutUpdatingPendingState() {
        var guard = new ThinGuard(0,2);
        assertThrows(IllegalArgumentException.class, () -> new ThinGuard(0,3));
        assertThrows(IllegalArgumentException.class, () -> guard.onFill(0,Side.SELL,1,0));
        quote(guard,at(2,100,2));
        assertThrows(IllegalArgumentException.class, () -> guard.onFill(1,Side.BUY,100,1));
        assertEquals(Quotes.EMPTY, quote(guard,at(2,101,2)));
    }

    @Test void malformedRestingOrdersCannotMaturePendingFillsOrPollutePredictors() {
        var guard = new ThinGuard(0,1);
        var reference = new ThinGuard(0,1);
        quote(guard,at(0,110,2));
        quote(reference,at(0,110,2));
        guard.onFill(0,Side.BUY,108,2);
        reference.onFill(0,Side.BUY,108,2);
        assertEquals(Quotes.EMPTY,guard.quote(at(1,105,2),1,105,-1,0,0,0,0));
        guard.onFill(1,Side.BUY,103,2);
        reference.onFill(1,Side.BUY,103,2);
        Market current = at(2,100,2);
        Quotes clean = quote(reference,current);
        assertTrue(clean.bidSize() > 1);
        assertEquals(clean, quote(guard,current));
    }

    @Test void extremePriceProjectionAndLeavesNeverProduceInvalidOrderNotional() {
        for (String name : EdgePolicy.NAMES) {
            var policy = new EdgePolicy(name,0);
            for (int i=0;i<10;i++) {
                Market m = new Market(i,Long.MAX_VALUE - 15,Long.MAX_VALUE - i,Long.MAX_VALUE,1,Long.MIN_VALUE);
                Quotes q = policy.quote(m, i%2==0 ? Long.MIN_VALUE : Long.MAX_VALUE,0,0,0,0,0,0);
                if (q.bidSize()>0) {
                    assertTrue(q.bid()>0 && q.bid()<m.ask());
                    assertDoesNotThrow(() -> Math.multiplyExact(q.bid(),q.bidSize()));
                }
                if (q.askSize()>0) {
                    assertTrue(q.ask()>m.bid());
                    assertDoesNotThrow(() -> Math.multiplyExact(q.ask(),q.askSize()));
                }
                if(q.bidSize()>0 && q.askSize()>0) assertTrue(q.bid()<q.ask());
            }
        }
    }
}
