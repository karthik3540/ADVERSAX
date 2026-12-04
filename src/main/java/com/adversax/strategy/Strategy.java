package com.adversax.strategy;

@FunctionalInterface
public interface Strategy {
    Quotes quote(Market market, long inventory);
}
