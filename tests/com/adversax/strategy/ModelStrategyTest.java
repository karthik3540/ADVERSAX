package com.adversax.strategy;

import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModelStrategyTest {
    private static final String[] NAMES = {"fixed", "inventory", "as", "flow", "volatility",
            "adaptive", "no-toxicity", "no-inventory", "no-volatility"};

    private static Market at(long step) { return new Market(step, 95, 105, 10, 10, 0); }

    private static Quotes single(String model, Market market, long inventory) {
        return Strategies.create(model, 2, 4, 100).quote(market, inventory);
    }

    @Test void finiteHorizonAsMatchesOneLotFormulaAndTerminalBoundary() {
        assertEquals(new Quotes(96, 102, 4, 4), single("as", at(0), 4));
        assertEquals(new Quotes(98, 102, 4, 4), single("as", at(100), 4));
    }

    @Test void inventorySkewMovesBothQuotesDownForLongInventory() {
        Quotes flat = single("inventory", at(1), 0);
        Quotes longQuotes = single("inventory", at(1), 16);
        assertTrue(longQuotes.bid() < flat.bid());
        assertTrue(longQuotes.ask() < flat.ask());
        assertEquals(flat, single("fixed", at(1), 16));
    }

    @Test void askIsProtectedFromAggressiveBuysAndBidFromAggressiveSells() {
        Market buys = new Market(0, 95, 105, 10, 10, 1_000);
        Market sells = new Market(0, 95, 105, 10, 10, -1_000);
        Quotes noToxic = single("no-toxicity", buys, 0);
        Quotes up = single("adaptive", buys, 0);
        Quotes down = single("adaptive", sells, 0);
        assertTrue(up.ask() > noToxic.ask());
        assertTrue(down.bid() < noToxic.bid());
        assertEquals(noToxic.bid(), up.bid());
        assertEquals(noToxic.ask(), down.ask());
    }

    @Test void ablationsRemoveSpecificChannelsAndFeeWideningCanBeEnabled() {
        assertEquals(single("no-inventory", at(0), 0), single("no-inventory", at(0), 16));
        Quotes lessVol = single("no-volatility", at(0), 0);
        Quotes base = single("adaptive", at(0), 0);
        assertTrue(base.ask() > lessVol.ask());
        assertTrue(base.bid() < lessVol.bid());
        Quotes fee = Strategies.create("adaptive", 2, 4, 100, 1).quote(at(0), 0);
        assertEquals(base.bid() - 1, fee.bid());
        assertEquals(base.ask() + 1, fee.ask());
    }

    @Test void sampledOfiUsesPriceChangesAndBothQueueSizes() {
        Signals signals = new Signals();
        signals.observe(at(0));
        signals.observe(new Market(1, 95, 105, 13, 7, 0));
        assertEquals(0.5 * Math.tanh(6.0 / 20), signals.flow(), 1e-12);
        assertEquals(1.5, signals.micropriceOffset(new Market(1, 95, 105, 13, 7, 0)), 1e-12);
        double prior = signals.flow();
        signals.observe(new Market(2, 96, 106, 5, 14, 0));
        assertEquals(0.5 * prior + 0.5 * Math.tanh(12.0 / 19), signals.flow(), 1e-12);
    }

    @Test void invalidOrRepeatedSnapshotsDoNotAffectNextQuote() {
        for (String name : NAMES) {
            Strategy x = Strategies.create(name, 1, 10, 80);
            Strategy y = Strategies.create(name, 1, 10, 80);
            x.quote(at(2), 0);
            y.quote(at(2), 0);
            assertEquals(Quotes.EMPTY, x.quote(new Market(2, 500, 800, 1, 1, 1000), 8));
            assertEquals(Quotes.EMPTY, x.quote(new Market(3, 500, 400, 1, 1, 1000), 8));
            assertEquals(y.quote(at(4), -2), x.quote(at(4), -2));
        }
    }

    @Test void extremeMarketsNeverWrapOrCrossForAnyModel() {
        for (String name : NAMES) {
            Strategy strategy = Strategies.create(name, 2, 1, Long.MAX_VALUE);
            SplittableRandom rng = new SplittableRandom(12);
            for (int i = 0; i < 500; i++) {
                long ask = rng.nextLong(2, Long.MAX_VALUE);
                long bid = rng.nextLong(1, ask);
                Quotes q = strategy.quote(new Market(i, bid, ask, rng.nextLong(1, Long.MAX_VALUE),
                        rng.nextLong(1, Long.MAX_VALUE), rng.nextLong()), rng.nextLong());
                if (q.askSize() > 0) assertTrue(q.ask() > bid);
                if (q.bidSize() > 0) assertTrue(q.bid() > 0 && q.bid() < ask);
                if (q.bidSize() > 0 && q.askSize() > 0) assertTrue(q.bid() < q.ask());
            }
        }
    }

    @Test void withdrawsWhenFloatingPointOffsetsCollapseBothQuotesOntoOneTick() {
        Market extreme = new Market(0, 1, (1L << 62) + 1, 5, 5, 0);
        Quotes quotes = Strategies.create("as", 1, 1, 20).quote(extreme, 1L << 59);
        assertEquals(Quotes.EMPTY, quotes);
    }

    @Test void validatesConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> Strategies.create("adaptive", 0, 1, 10));
        assertThrows(IllegalArgumentException.class, () -> Strategies.create("adaptive", 1, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> Strategies.create("adaptive", 1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> Strategies.create("adaptive", 1, 1, 10, -1));
        assertThrows(IllegalArgumentException.class, () -> Strategies.create("unrecognized", 1, 1, 10));
    }
}
