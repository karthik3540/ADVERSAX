package com.adversax.portfolio;

import com.adversax.domain.*;
import org.junit.jupiter.api.Test;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

class AccountTest {
    private static Fill trade(long id, long quantity) {
        return new Fill(id, new Order(1, "buyer", Side.BUY, 100, 10),
                new Order(2, "seller", Side.SELL, 99, 10), 100, quantity);
    }

    @Test void pricesFeesAndTerminalValuationAreExact() {
        var buyer = new Account("buyer", 1200, 2);
        var seller = new Account("seller", 800, 2);
        for (var account : new Account[]{buyer, seller}) assertTrue(account.apply(trade(1, 3)));
        assertEquals(894, buyer.cash());
        assertEquals(3, buyer.inventory());
        assertEquals(3, buyer.pnl(103));
        assertEquals(-15, seller.pnl(103));
        assertEquals(2000, buyer.equity(103) + seller.equity(103) + buyer.fees() + seller.fees());
        assertThrows(IllegalArgumentException.class, () -> buyer.equity(0));
        assertFalse(new Account("observer", 0, 1).apply(trade(1, 2)));
    }

    @Test void exactReplayIgnoredButCorruptionAndCumulativeOverfillRejected() {
        var buyer = new Account("buyer", 1500, 0);
        assertTrue(buyer.apply(trade(9, 6)));
        assertFalse(buyer.apply(trade(9, 6)));
        assertThrows(IllegalArgumentException.class, () -> buyer.apply(trade(9, 5)));
        assertThrows(IllegalArgumentException.class, () -> buyer.apply(trade(10, 5)));
        assertTrue(buyer.apply(trade(10, 4)));
        assertEquals(10, buyer.inventory());
        assertEquals(500, buyer.cash());
    }

    @Test void cashOverflowCannotPartiallyApplyAFill() {
        var s = new Account("seller", Long.MAX_VALUE, 2);
        var fill = trade(1, 1);
        assertThrows(ArithmeticException.class, () -> s.apply(fill));
        assertFalse(s.hasSettled(fill));
        assertEquals(Long.MAX_VALUE, s.cash());
        assertEquals(0, s.inventory());
        assertEquals(0, s.fees());
    }

    @Test void seededConservationOverBothSidesAndMixedExecutionRoles() {
        var random = new Random(345292);
        var a = new Account("a", 100_000, 2);
        var b = new Account("b", 100_000, 3);
        for (int i = 1; i <= 3_000; i++) {
            long price = 90 + random.nextInt(20);
            long size = 1 + random.nextInt(8);
            boolean buy = random.nextBoolean();
            var maker = new Order(i * 2L, "a", buy ? Side.BUY : Side.SELL, price, size);
            var taker = new Order(i * 2L + 1, "b", buy ? Side.SELL : Side.BUY, price, size);
            var fill = new Fill(i, maker, taker, price, size);
            assertTrue(a.apply(fill));
            assertTrue(b.apply(fill));
            assertFalse(a.apply(fill));
            assertEquals(0, a.inventory() + b.inventory());
            assertEquals(200_000, a.cash() + b.cash() + a.fees() + b.fees());
            long mark = 75 + random.nextInt(50);
            assertEquals(-a.fees() - b.fees(), a.pnl(mark) + b.pnl(mark));
        }
    }
}
