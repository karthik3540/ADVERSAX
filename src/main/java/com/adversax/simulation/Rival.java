package com.adversax.simulation;

import com.adversax.domain.Fill;
import com.adversax.domain.Order;
import com.adversax.execution.OrderTracker;
import com.adversax.portfolio.Account;
import com.adversax.risk.Risk;
import com.adversax.strategy.Market;
import com.adversax.strategy.Quotes;
import com.adversax.strategy.Strategies;
import com.adversax.strategy.Strategy;

import java.util.SplittableRandom;

/** Independent participant in the local competitive venue. */
final class Rival {
    private static final long SEED_SALT = 0xB38E_492F_C170_5A6DL;
    private static final Quotes EMPTY = new Quotes(0, 0, 0, 0);
    private static final String[] MODELS = {"fixed", "inventory", "flow", "as"};

    private final Strategy strategy;
    private final Account account;
    private final OrderTracker tracker;
    private final Risk risk;
    private final long stopLoss;
    private long peak;
    private long latestStep = -1;
    private boolean usable;
    private boolean halted;

    Rival(Config config) {
        SplittableRandom parameters = new SplittableRandom(config.seed() ^ SEED_SALT);
        String model = MODELS[parameters.nextInt(MODELS.length)];
        int halfSpread = parameters.nextInt(1, 5);
        strategy = Strategies.create(model, halfSpread, config.size(), config.steps(), config.fee());
        account = new Account("rival", config.cash(), config.fee());
        tracker = new OrderTracker(account);
        risk = new Risk(config.limit(), config.size(), 100_000_000L, 0);
        stopLoss = config.stopLoss();
        peak = config.cash();
    }

    Quotes quote(Market market) {
        if (market.step() <= latestStep) return EMPTY;
        latestStep = market.step();
        usable = market.bid() > 0 && market.bid() < market.ask()
                && market.bidDepth() > 0 && market.askDepth() > 0;
        if (!usable || halted) return EMPTY;
        long midpoint = market.bid() + (market.ask() - market.bid()) / 2;
        long equity = account.equity(midpoint);
        peak = Math.max(peak, equity);
        if (Math.subtractExact(peak, equity) >= stopLoss) {
            halted = true;
            return EMPTY;
        }
        return strategy.quote(market, account.inventory());
    }

    boolean submit(Order order, long step) {
        if (halted || !usable || !risk.allows(order, tracker, latestStep, step)) return false;
        tracker.submit(order);
        tracker.acknowledge(order.id());
        return true;
    }

    void cancel(long id) {
        tracker.requestCancel(id);
        tracker.confirmCancel(id);
    }

    void settle(Fill fill) {
        tracker.apply(fill);
    }
}
