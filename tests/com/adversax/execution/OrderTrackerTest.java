package com.adversax.execution;

import com.adversax.domain.*;
import com.adversax.portfolio.Account;
import org.junit.jupiter.api.Test;
import static com.adversax.execution.OrderTracker.State.*;
import static org.junit.jupiter.api.Assertions.*;

class OrderTrackerTest {
    final Order buy = new Order(1, "x", Side.BUY, 99, 10);
    final Account account = new Account("x", 1_000, 1);
    final OrderTracker tracker = new OrderTracker(account);

    Fill fill(long id, long size) {
        return new Fill(id, new Order(2, "y", Side.SELL, 98, 10), buy, 98, size);
    }

    @Test void fillBeforeAckPartialFillDuringCancelAndCancelOvertakingLastFill() {
        tracker.submit(buy);
        assertEquals(1000, tracker.reservedBuyCash());
        assertEquals(PENDING, tracker.state(1));
        tracker.apply(fill(1, 2));
        tracker.acknowledge(1);
        tracker.requestCancel(1);
        assertEquals(CANCEL_PENDING, tracker.state(1));
        tracker.apply(fill(2, 1));
        tracker.confirmCancel(1, 6);
        tracker.confirmCancel(1, 6);
        assertEquals(AWAITING_FILLS, tracker.state(1));
        assertEquals(3, tracker.liveBuyLots());
        assertEquals(300, tracker.reservedBuyCash());
        assertFalse(tracker.apply(fill(2, 1)));
        assertThrows(IllegalArgumentException.class, () -> tracker.apply(fill(3, 4)));
        assertEquals(3, account.inventory());
        tracker.apply(fill(3, 3));
        assertEquals(CANCELED, tracker.state(1));
        tracker.acknowledge(1);
        tracker.confirmCancel(1, 6);
        assertEquals(0, tracker.reservedBuyCash());
        assertEquals(0, tracker.liveBuyLots());
        assertEquals(6, account.inventory());
        assertEquals(406, account.cash());
    }

    @Test void rejectionAndCancellationReleaseExactlyOnce() {
        var sell = new Order(3, "x", Side.SELL, 98, 2);
        tracker.submit(sell);
        tracker.requestCancel(3);
        tracker.reject(3);
        tracker.reject(3);
        assertEquals(0, tracker.liveSellLots());
        assertThrows(IllegalStateException.class, () -> tracker.acknowledge(3));
        assertThrows(IllegalArgumentException.class, () -> tracker.submit(sell));
        tracker.submit(buy);
        assertThrows(IllegalStateException.class, () -> tracker.confirmCancel(1));
        tracker.acknowledge(1);
        tracker.requestCancel(1);
        assertThrows(IllegalStateException.class, () -> tracker.reject(1));
        tracker.apply(fill(1, 10));
        assertEquals(FILLED, tracker.state(1));
        tracker.confirmCancel(1, 10);
        assertFalse(tracker.apply(fill(1, 10)));
    }

    @Test void failedFinancialPostingPreservesReservationAndState() {
        var tracker = new OrderTracker(new Account("x", Long.MIN_VALUE, 0));
        tracker.submit(buy);
        assertThrows(ArithmeticException.class, () -> tracker.apply(fill(1, 10)));
        assertEquals(10, tracker.remaining(1));
        assertEquals(990, tracker.reservedBuyCash());
        assertEquals(PENDING, tracker.state(1));
    }

    @Test void failedAggregateReservationCanBeRetriedWithoutPoisoningId() {
        var tracker = new OrderTracker(new Account("x", Long.MAX_VALUE, 0));
        tracker.submit(new Order(1, "x", Side.BUY, Long.MAX_VALUE, 1));
        var second = new Order(2, "x", Side.BUY, 1, 1);
        assertThrows(ArithmeticException.class, () -> tracker.submit(second));
        assertEquals(1, tracker.liveBuyLots());
        tracker.reject(1);
        tracker.submit(second);
        assertEquals(1, tracker.reservedBuyCash());
    }
}
