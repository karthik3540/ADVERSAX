package com.adversax.adapter;

import com.adversax.domain.Side;
import com.adversax.strategy.Market;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MarketFeedTest {
    private final MarketFeed feed = new MarketFeed(2);
    private Market quote(long step) { return new Market(step, 99, 102, 4, 8, 1); }

    @Test void incrementalUpdateChangesOnlyItsSideAndCarriesObservableVolume() {
        assertTrue(feed.current(0).isEmpty());
        assertEquals(quote(0), feed.snapshot(10, quote(0), 0).orElseThrow());
        assertEquals(new Market(0, 100, 102, 5, 8, -4),
                feed.update(11, 0, Side.BUY, 100, 5, -4, 0).orElseThrow());
        assertEquals(new Market(1, 100, 103, 5, 12, 3),
                feed.update(12, 1, Side.SELL, 103, 12, 3, 1).orElseThrow());
        assertEquals(1, feed.current(3).orElseThrow().step());
    }

    @Test void gapInvalidatesBookUntilSnapshotCoveringObservedGap() {
        feed.snapshot(5, quote(0), 0);
        assertTrue(feed.update(7, 1, Side.BUY, 100, 4, 1, 1).isEmpty());
        assertTrue(feed.update(6, 1, Side.BUY, 100, 4, 1, 1).isEmpty());
        assertTrue(feed.snapshot(6, quote(1), 1).isEmpty());
        assertTrue(feed.snapshot(7, quote(1), 1).isPresent());
        assertTrue(feed.update(7, 1, Side.SELL, 102, 3, 1, 1).isEmpty());
        assertTrue(feed.current(1).isEmpty());
    }

    @Test void staleFeedFutureEventAndBackwardsClockRequireResync() {
        assertTrue(feed.snapshot(1, quote(3), 3).isPresent());
        assertTrue(feed.current(6).isEmpty());
        assertTrue(feed.update(2, 6, Side.BUY, 99, 3, 0, 6).isEmpty());
        assertTrue(feed.snapshot(3, quote(3), 6).isEmpty());
        assertTrue(feed.snapshot(999, quote(8), 6).isEmpty());
        assertTrue(feed.snapshot(3, quote(6), 6).isPresent());
        assertTrue(feed.current(5).isEmpty());
        assertTrue(feed.snapshot(4, quote(5), 6).isEmpty());
        assertTrue(feed.snapshot(4, quote(6), 6).isPresent());
    }

    @Test void invalidLevelsAndDisconnectSuppressQuotesOnBothSides() {
        feed.snapshot(0, quote(0), 0);
        assertTrue(feed.update(1, 1, Side.BUY, 102, 1, 0, 1).isEmpty());
        assertTrue(feed.snapshot(1, new Market(1, 0, 102, 0, 8, 0), 1).isEmpty());
        assertTrue(feed.snapshot(1, new Market(1, 99, 102, 8, -1, 0), 1).isEmpty());
        assertTrue(feed.snapshot(1, quote(1), 1).isPresent());
        assertTrue(feed.disconnect().isEmpty());
        assertTrue(feed.snapshot(0, quote(0), 1).isEmpty());
        assertTrue(feed.update(2, 1, Side.BUY, 99, 4, 0, 1).isEmpty());
        assertTrue(feed.snapshot(2, quote(1), 1).isPresent());
    }

    @Test void maxSequenceCannotWrapToStartNewSession() {
        assertTrue(feed.snapshot(Long.MAX_VALUE, quote(0), 0).isPresent());
        assertTrue(feed.update(Long.MIN_VALUE, 0, Side.BUY, 99, 1, 0, 0).isEmpty());
        assertTrue(feed.snapshot(0, quote(1), 1).isEmpty());
    }
}
