package com.adversax.domain;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DomainTest {
    @Test void monetaryUnitsMustBePositiveAndRepresentable() {
        assertThrows(ArithmeticException.class, () -> new Order(1,"a",Side.BUY,Long.MAX_VALUE,2));
        assertThrows(IllegalArgumentException.class, () -> new Order(1,"a",Side.SELL,0,2));
    }
    @Test void executionMustRespectBothLimitsAndQuantity() {
        var buy = new Order(1,"b",Side.BUY,100,1);
        var sell = new Order(2,"s",Side.SELL,101,2);
        assertThrows(IllegalArgumentException.class, () -> new Fill(1,buy,sell,100,1));
        assertThrows(IllegalArgumentException.class, () -> new Fill(1,sell,buy,101,2));
    }
}
