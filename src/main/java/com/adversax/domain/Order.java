package com.adversax.domain;

import java.util.Objects;

public record Order(long id, String owner, Side side, long price, long quantity) {
    public Order {
        Objects.requireNonNull(owner);
        Objects.requireNonNull(side);
        if (id <= 0 || owner.isBlank() || price <= 0 || quantity <= 0)
            throw new IllegalArgumentException("invalid order");
        Math.multiplyExact(price, quantity);
    }
}
