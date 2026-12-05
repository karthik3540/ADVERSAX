package com.adversax.simulation;

import com.adversax.domain.Fill;
import com.adversax.domain.Side;
import com.adversax.strategy.Market;
import com.adversax.strategy.Quotes;

import java.util.List;

/** Offline observer of the legacy model. It cannot affect quotes, matches, state or the random tape. */
final class LegacyAttribution {
    static final class Bucket {
        final String label;
        final long upper;
        long fills, lots, refreshLots, peakDistance, edge, newFillMove, carry, fees, exit;
        long inventory, netFillsThisStep;

        Bucket(String label, long upper) { this.label = label; this.upper = upper; }
        long liquidationPnl() { return edge + newFillMove + carry - fees - exit; }
    }

    final List<Bucket> buckets = List.of(new Bucket("0-3", 3), new Bucket("4-10", 10),
            new Bucket("11-25", 25), new Bucket("26-100", 100), new Bucket("101+", Long.MAX_VALUE));
    private final Config config;
    private long cash;
    private long inventory;
    Market lastMarket;
    Quotes lastDecision;
    LegacyAttribution(Config config) { this.config = config; cash = config.cash(); }

    void observe(Market quote) { lastMarket = quote; }
    void decision(Quotes quote) { lastDecision = quote; }

    void fill(Fill fill, long mark) {
        boolean focalMaker = fill.maker().owner().equals("adversax");
        var own = focalMaker ? fill.maker() : fill.taker();
        if (!own.owner().equals("adversax")) throw new IllegalStateException("foreign execution reached attribution");
        long signed = own.side() == Side.BUY ? fill.quantity() : -fill.quantity();
        long distance = Math.abs(fill.price() - mark);
        var b = buckets.stream().filter(bucket -> distance <= bucket.upper).findFirst().orElseThrow();
        b.fills++;
        b.lots += fill.quantity();
        if (!fill.taker().owner().equals("flow")) b.refreshLots += fill.quantity();
        b.peakDistance = Math.max(distance, b.peakDistance);
        b.edge += signed * (mark - fill.price());
        b.fees += config.fee() * fill.quantity();
        b.netFillsThisStep += signed;
        inventory += signed;
        cash -= signed * fill.price() + config.fee() * fill.quantity();
        if (Math.abs(inventory) > config.limit() || cash < 0)
            throw new IllegalStateException("position or funding invariant failed during forensic replay");
    }

    void closeStep(long movement) {
        for (Bucket b : buckets) {
            b.carry += b.inventory * movement;
            b.newFillMove += b.netFillsThisStep * movement;
            b.inventory += b.netFillsThisStep;
            b.netFillsThisStep = 0;
        }
    }

    void closeRun(Result result, long bidWidth, long askWidth) {
        long exitPerLot = (inventory > 0 ? bidWidth : askWidth) + config.fee();
        long total = 0, edge = 0, markout = 0, fees = 0, lots = 0;
        for (Bucket b : buckets) {
            // Allocate the net position's single auction price to each signed source contribution.
            b.exit = Long.signum(inventory) * b.inventory * exitPerLot;
            total += b.liquidationPnl();
            edge += b.edge;
            markout += b.edge + b.newFillMove;
            fees += b.fees;
            lots += b.lots;
        }
        if (result.cash() != cash || result.inventory() != inventory || total != result.liquidationPnl()
                || edge != result.spreadCapture() || markout != result.signedMarkout()
                || fees != result.fees() || lots != result.filledLots()
                || cash + inventory * result.mark() - config.cash() != result.pnl())
            throw new IllegalStateException("forensic replay failed ledger reconciliation");
    }
}
