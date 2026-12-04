package com.adversax.risk;

import com.adversax.domain.*;
import com.adversax.execution.OrderTracker;
import com.adversax.portfolio.Account;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RiskTest {
    final Order buy = new Order(1, "x", Side.BUY, 100, 2);
    final Order sell = new Order(2, "x", Side.SELL, 105, 2);
    final Risk risk = new Risk(10, 3, 250, 2);

    @Test void acceptsInclusiveBoundsAndRejectsStaleOrFutureMarket() {
        assertTrue(risk.allows(buy, 8, 0, 0, 100, 102));
        assertFalse(risk.allows(buy, 8, 0, 0, 100, 103));
        assertFalse(risk.allows(buy, 8, 0, 0, 103, 102));
        assertFalse(risk.allows(buy, 8, 0, 0, -1, 0));
        assertFalse(risk.allows(new Order(3, "x", Side.BUY, 126, 2), 0, 0, 0, 0, 0));
        assertFalse(risk.allows(new Order(4, "x", Side.BUY, 1, 4), 0, 0, 0, 0, 0));
    }

    @Test void oppositeReservationsNeverOffsetAndOverflowFailsClosed() {
        assertFalse(risk.allows(buy, 7, 2, 8, 1, 1));
        assertFalse(risk.allows(sell, -7, 8, 2, 1, 1));
        assertFalse(risk.allows(buy, 0, Long.MAX_VALUE, 0, 0, 0));
        assertFalse(risk.allows(sell, Long.MIN_VALUE, 0, 0, 0, 0));
        assertFalse(risk.allows(sell, 0, -1, 0, 0, 0));
    }

    @Test void feeInclusiveCashReservationSurvivesCancelUntilConfirmed() {
        var tracker = new OrderTracker(new Account("x", 403, 1));
        assertTrue(risk.allows(buy, tracker, 0, 0));
        tracker.submit(buy);
        tracker.requestCancel(1);
        var second = new Order(3, "x", Side.BUY, 100, 2);
        assertFalse(risk.allows(second, tracker, 1, 1));
        tracker.confirmCancel(1);
        assertTrue(risk.allows(second, tracker, 1, 1));
    }

    @Test void everyAdmittedFillSubsetStaysInsidePositionLimits() {
        for (int q = -10; q <= 10; q++)
            for (int b = 0; b <= 10; b++)
                for (int s = 0; s <= 10; s++)
                    if (risk.allows(buy, q, b, s, 0, 0))
                        for (int filledBuys = 0; filledBuys <= b + buy.quantity(); filledBuys++)
                            for (int filledSells = 0; filledSells <= s; filledSells++)
                                assertTrue(Math.abs(q + filledBuys - filledSells) <= 10);
    }

    @Test void sellFeeAbovePriceCannotSpendCashReservedForAnotherOrder() {
        var tracker = new OrderTracker(new Account("x", 29, 10));
        var lowSell = new Order(5, "x", Side.SELL, 1, 2);
        assertTrue(risk.allows(lowSell, tracker, 0, 0));
        tracker.submit(lowSell);
        assertEquals(18, tracker.reservedCash());
        assertFalse(risk.allows(new Order(6, "x", Side.BUY, 2, 1), tracker, 0, 0));
        var execution = new Fill(1, lowSell, new Order(7, "y", Side.BUY, 2, 1), 1, 1);
        tracker.apply(execution);
        assertEquals(20, tracker.account().cash());
        assertEquals(9, tracker.reservedCash());
        assertTrue(risk.allows(new Order(8, "x", Side.BUY, 1, 1), tracker, 0, 0));
    }
}
