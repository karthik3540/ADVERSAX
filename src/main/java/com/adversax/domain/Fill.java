package com.adversax.domain;

import java.util.Objects;

public record Fill(long id, Order maker, Order taker, long price, long quantity) {
    public Fill {
        Objects.requireNonNull(maker);
        Objects.requireNonNull(taker);
        if (id <= 0 || maker.id() == taker.id() || maker.owner().equals(taker.owner())
                || maker.side() == taker.side() || price != maker.price() || quantity <= 0
                || quantity > Math.min(maker.quantity(), taker.quantity())
                || (taker.side() == Side.BUY ? price > taker.price() : price < taker.price()))
            throw new IllegalArgumentException("invalid execution");
    }
}
