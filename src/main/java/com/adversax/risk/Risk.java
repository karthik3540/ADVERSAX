package com.adversax.risk;

import com.adversax.domain.Order;
import com.adversax.domain.Side;
import com.adversax.execution.OrderTracker;
import com.adversax.portfolio.Account;

/** Stateless pretrade checks. All quantity arguments are lots and prices are ticks per lot. */
public record Risk(long positionLimit, long maxOrder, long maxNotional, long maxAge) {
    public Risk {
        if (positionLimit <= 0 || maxOrder <= 0 || maxNotional <= 0 || maxAge < 0)
            throw new IllegalArgumentException("invalid risk limits");
    }

    public boolean allows(Order order, long inventory, long liveBuyLots, long liveSellLots,
                          long marketStep, long now) {
        if (order == null || liveBuyLots < 0 || liveSellLots < 0 || marketStep < 0
                || now < marketStep || now - marketStep > maxAge || order.quantity() > maxOrder
                || order.price() > maxNotional / order.quantity()) return false;
        try {
            long buys = order.side() == Side.BUY ? Math.addExact(liveBuyLots, order.quantity()) : liveBuyLots;
            long sells = order.side() == Side.SELL ? Math.addExact(liveSellLots, order.quantity()) : liveSellLots;
            return Math.addExact(inventory, buys) <= positionLimit
                    && Math.subtractExact(inventory, sells) >= -positionLimit;
        } catch (ArithmeticException overflow) {
            return false;
        }
    }

    /** Also backs worst-case execution debits and fees with available cash. */
    public boolean allows(Order order, OrderTracker tracker, long marketStep, long now) {
        Account account = tracker.account();
        if (!allows(order, account.inventory(), tracker.liveBuyLots(), tracker.liveSellLots(), marketStep, now)
                || !order.owner().equals(account.owner()) || !tracker.hasFeeCapacity(order.quantity())
                || !tracker.hasCashHeadroom(order)) return false;
        try {
            long needed = Math.addExact(tracker.reservedCash(), tracker.cashRequired(order));
            return needed <= account.cash();
        } catch (ArithmeticException overflow) {
            return false;
        }
    }
}
