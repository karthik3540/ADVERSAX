package com.adversax.strategy;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FixedTest {
    @Test void roundsOutwardsAtOddSpread() {
        Strategy fixed = Strategies.create("fixed", 2, 3, 100);
        assertEquals(new Quotes(98, 103, 3, 3), fixed.quote(new Market(0, 99, 102, 1, 2, 0), 19));
    }

    @Test void rejectsCrossedEmptyAndStaleInputs() {
        Strategy fixed = Strategies.create("fixed", 1, 1, 100);
        assertEquals(Quotes.EMPTY, fixed.quote(new Market(1, 99, 98, 1, 2, 0), 0));
        assertEquals(Quotes.EMPTY, fixed.quote(new Market(2, 99, 102, 0, 2, 0), 0));
        assertEquals(Quotes.EMPTY, fixed.quote(new Market(2, 99, 102, 2, 2, 0), 0));
    }

    @Test void highPricesRemainIntegerExactAndUnrepresentableAskIsSuppressed() {
        Strategy fixed = Strategies.create("fixed", 2, 1, 10);
        assertEquals(new Quotes(Long.MAX_VALUE - 3, 0, 1, 0), fixed.quote(
                new Market(0, Long.MAX_VALUE - 2, Long.MAX_VALUE, 1, 1, 0), 0));
    }
}
