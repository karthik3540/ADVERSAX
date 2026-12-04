package com.adversax.exchange;

import com.adversax.domain.Fill;
import com.adversax.domain.Order;
import com.adversax.domain.Side;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class BookTest {
    private final Book book = new Book();

    private static Order order(long id, String owner, Side side, long price, long size) {
        return new Order(id, owner, side, price, size);
    }

    @Test void consumesBestThenEarliestAndTradesAtMakerPrice() {
        Order worse = order(1, "a", Side.SELL, 101, 2);
        Order first = order(9, "b", Side.SELL, 100, 3);
        Order last = order(2, "c", Side.SELL, 100, 4);
        book.submit(worse);
        book.submit(first);
        book.submit(last);
        assertEquals(7, book.askDepth());
        var buy = order(3, "d", Side.BUY, 120, 5);
        assertEquals(List.of(new Fill(1, first, buy, 100, 3),
                             new Fill(2, last, buy, 100, 2)), book.submit(buy));
        assertEquals(2, book.remaining(last.id()));
        assertTrue(book.cancel(last.id()));
        assertFalse(book.cancel(last.id()));
        assertEquals(101, book.bestAsk());
        assertEquals(2, book.askDepth());
        assertEquals(0, book.bestBid());
        assertThrows(IllegalArgumentException.class, () -> book.submit(first));
    }

    @Test void selfTradeCancelsIncomingRemainderOnly() {
        var first = order(1, "x", Side.BUY, 102, 2);
        var self = order(2, "y", Side.BUY, 101, 3);
        var behind = order(3, "z", Side.BUY, 101, 4);
        for (var maker : List.of(first, self, behind)) book.submit(maker);
        var incoming = order(4, "y", Side.SELL, 90, 20);
        assertEquals(List.of(new Fill(1, first, incoming, 102, 2)), book.submit(incoming));
        assertEquals(0, book.remaining(4));
        assertEquals(3, book.remaining(2));
        assertEquals(7, book.bidDepth());
        assertEquals(0, book.bestAsk());
        assertThrows(IllegalArgumentException.class, () -> book.submit(incoming));
    }

    @Test void aggregatedDepthOverflowIsAtomic() {
        var max = order(1, "a", Side.BUY, 1, Long.MAX_VALUE);
        var one = order(2, "b", Side.BUY, 1, 1);
        book.submit(max);
        assertThrows(ArithmeticException.class, () -> book.submit(one));
        assertEquals(Long.MAX_VALUE, book.bidDepth());
        assertTrue(book.cancel(1));
        assertDoesNotThrow(() -> book.submit(one));
        assertEquals(1, book.bidDepth());
    }

    @Test void rejectsMalformedDomainObjectsBeforeTheyCanEnterTheBook() {
        assertThrows(IllegalArgumentException.class, () -> order(0, "a", Side.BUY, 10, 1));
        assertThrows(IllegalArgumentException.class, () -> order(1, "", Side.BUY, 10, 1));
        assertThrows(IllegalArgumentException.class, () -> order(1, "a", Side.BUY, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> order(1, "a", Side.BUY, 1, -1));
        assertThrows(ArithmeticException.class, () -> order(1, "a", Side.BUY, 2, Long.MAX_VALUE));
    }

    @Test void replayMatchesLinearScanReferenceAcrossRandomOrderAndCancelSequences() {
        for (int seed = 0; seed < 20; seed++) {
            var rng = new Random(seed);
            var actual = new Book();
            var reference = new Reference();
            for (int id = 1; id <= 300; id++) {
                if (rng.nextInt(5) == 0) {
                    int target = 1 + rng.nextInt(id);
                    assertEquals(reference.live.remove((long) target) != null, actual.cancel(target));
                    assertEquals(0, actual.remaining(target));
                } else {
                    var side = rng.nextBoolean() ? Side.BUY : Side.SELL;
                    var incoming = order(id, "owner-" + rng.nextInt(5), side,
                            96 + rng.nextInt(9), 1 + rng.nextInt(14));
                    var matches = reference.submit(incoming);
                    assertEquals(matches, actual.submit(incoming), "seed " + seed + ", id " + id);
                    for (var fill : matches)
                        assertEquals(reference.left(fill.maker().id()), actual.remaining(fill.maker().id()));
                    assertEquals(reference.left(id), actual.remaining(id));
                }
                assertEquals(reference.best(Side.BUY), actual.bestBid());
                assertEquals(reference.best(Side.SELL), actual.bestAsk());
                assertEquals(reference.depth(Side.BUY), actual.bidDepth());
                assertEquals(reference.depth(Side.SELL), actual.askDepth());
                assertTrue(actual.bestAsk() == 0 || actual.bestBid() < actual.bestAsk());
            }
        }
    }

    /** Independent oracle rescans the entire arrival-ordered map to select each maker. */
    private static final class Reference {
        record Entry(Order order, long left) {}
        final Map<Long, Entry> live = new LinkedHashMap<>();
        long lastFill;

        List<Fill> submit(Order incoming) {
            var fills = new ArrayList<Fill>();
            long left = incoming.quantity();
            var opposite = incoming.side() == Side.BUY ? Side.SELL : Side.BUY;
            while (left > 0) {
                long price = best(opposite);
                if (price == 0 || (incoming.side() == Side.BUY ? price > incoming.price() : price < incoming.price()))
                    break;
                var maker = live.values().stream().filter(e -> e.order().side() == opposite
                        && e.order().price() == price).findFirst().orElseThrow();
                if (maker.order().owner().equals(incoming.owner())) return fills;
                long qty = Math.min(left, maker.left());
                fills.add(new Fill(++lastFill, maker.order(), incoming, price, qty));
                left -= qty;
                if (qty == maker.left()) live.remove(maker.order().id());
                else live.put(maker.order().id(), new Entry(maker.order(), maker.left() - qty));
            }
            if (left > 0) live.put(incoming.id(), new Entry(incoming, left));
            return fills;
        }

        long left(long id) { return live.containsKey(id) ? live.get(id).left() : 0; }

        long best(Side side) {
            return live.values().stream().map(Entry::order).filter(o -> o.side() == side)
                    .map(Order::price).min(side == Side.BUY ? Comparator.reverseOrder() : Comparator.naturalOrder())
                    .orElse(0L);
        }

        long depth(Side side) {
            long best = best(side);
            return live.values().stream().filter(e -> e.order().side() == side && e.order().price() == best)
                    .mapToLong(Entry::left).sum();
        }
    }
}
