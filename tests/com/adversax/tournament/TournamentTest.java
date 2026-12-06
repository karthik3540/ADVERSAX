package com.adversax.tournament;

import com.adversax.domain.Order;
import com.adversax.domain.Side;
import com.adversax.exchange.Book;
import com.adversax.strategy.Market;
import com.adversax.strategy.Quotes;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TournamentTest {
    private static final Quotes EMPTY = new Quotes(0, 0, 0, 0);
    private static final List<String> STRATEGIES = List.of("fixed", "as", "adaptive", "v2", "v2-no-queue");

    @Test void replaysIdenticallyWithDelayedMessagesAndBoundsEverySeat() {
        for (int seed = 0; seed < 8; seed++) {
            var r = new Rules(seed, 160, 2, seed % 3, seed % 4, 4, 8, 3, 65);
            var ranks = Tournament.run(r, STRATEGIES);
            assertEquals(ranks, Tournament.run(r, STRATEGIES));
            assertEquals(STRATEGIES, ranks.stream().map(Standing::strategy).toList());
            assertTrue(ranks.stream().mapToLong(Standing::filled).sum() > 0);
            for (var s : ranks) {
                assertEquals(0, s.violations());
                assertEquals(s.filled() * r.fee(), s.fees());
                assertTrue(s.peakInventory() <= 30);
                assertTrue(Math.abs(s.terminalInventory()) <= s.peakInventory());
                assertTrue(s.drawdown() >= Math.max(0, -s.net()));
                assertTrue(s.quotedSteps() <= r.steps());
            }
        }
    }

    @Test void allEntrantsReceiveIdenticalSnapshotsIncludingSignedTape() {
        List<Market> left = new ArrayList<>(), right = new ArrayList<>();
        var recording = new Tournament.Entrant("one", (m,i,b,bl,a,al,bq,aq) -> {
            left.add(m);
            return new Quotes(m.bid(),m.ask(),1,1);
        }, false);
        var idle = new Tournament.Entrant("two", (m,i,b,bl,a,al,bq,aq) -> {
            right.add(m);
            return EMPTY;
        }, false);
        var standings = Tournament.play(new Rules(88, 100, 1, 0, 3, 3, 5, 1, 20), List.of(recording,idle));
        assertEquals(left, right);
        assertEquals(100, left.size());
        assertTrue(left.stream().anyMatch(m -> m.signedVolume() != 0));
        assertEquals(0, standings.get(1).net());
    }

    @Test void identicalOrdersCanKeepPriorityWhileForcedRefreshReenters() {
        QuotePolicy dormant = (m,i,b,bl,a,al,bq,aq) -> new Quotes(9_000,11_000,1,1);
        var participants = List.of(new Tournament.Entrant("keep",dormant,false),
                new Tournament.Entrant("refresh",dormant,true));
        var scores = Tournament.play(new Rules(7,30,0,0,0,3,3,0,0),participants);
        assertEquals(2, scores.get(0).submissions());
        assertEquals(58, scores.get(0).retainedSides());
        assertEquals(60, scores.get(1).submissions());
        assertEquals(0, scores.get(1).retainedSides());
        assertEquals(0, scores.get(0).filled());
        assertEquals(0, scores.get(1).filled());
    }

    @Test void snapshotTapeIncludesRefreshTradesAndIocsExactlyOnce() {
        long[] expectedVolume = {0};
        int[] refreshTrades = {0};
        var watching = new Tournament.Entrant("observer",(m,i,b,bl,a,al,bq,aq) -> {
            assertEquals(expectedVolume[0],m.signedVolume(),"step " + m.step());
            expectedVolume[0] = 0;
            return new Quotes(m.ask()-1,m.bid()+1,2,2);
        },true);
        Tournament.play(new Rules(77,150,0,0,2,2,3,4,65), List.of(watching), fill -> {
            if (fill.taker().owner().equals("background")) refreshTrades[0]++;
            expectedVolume[0] += fill.taker().side()==Side.BUY ? fill.quantity() : -fill.quantity();
        });
        assertTrue(refreshTrades[0] > 0);
    }

    @Test void delayedSubmissionsAreInvisibleUntilDueAndCrossesAreRejected() {
        var passive = new Tournament.Entrant("passive",(m,i,b,bl,a,al,bq,aq) ->
                new Quotes(9000,11000,1,1), false);
        var crossing = new Tournament.Entrant("crossing",(m,i,b,bl,a,al,bq,aq) ->
                new Quotes(15_000,8_000,2,2), false);
        var result = Tournament.play(new Rules(7,10,1,3,0,4,5,1,10),List.of(passive,crossing));
        assertEquals(7,result.get(0).quotedSteps());
        assertEquals(0,result.get(1).quotedSteps());
        assertEquals(0,result.get(1).filled());
        assertTrue(result.get(1).rejects() > 0);
    }

    @Test void fillDuringCancelDelayReachesLedgerAndIsChargedOnce() {
        boolean filledAfterWithdrawal = false;
        for (int seed=0; seed<25 && !filledAfterWithdrawal; seed++) {
            List<Long> inventory = new ArrayList<>();
            var once = new Tournament.Entrant("withdraw",(m,i,b,bl,a,al,bq,aq) -> {
                inventory.add(i);
                return m.step()==0 ? new Quotes(m.ask()-1,0,4,0) : EMPTY;
            },false);
            var result = Tournament.play(new Rules(seed,10,2,0,4,2,6,1,0), List.of(once)).get(0);
            // Inventory at decision 1 includes all deliveries before issuing the cancellation.
            if (Math.abs(result.terminalInventory()) > Math.abs(inventory.get(1))) {
                assertEquals(result.filled()*2,result.fees());
                assertEquals(result.filled(),result.terminalInventory());
                assertTrue(result.filled()<=4);
                filledAfterWithdrawal = true;
            }
        }
        assertTrue(filledAfterWithdrawal);
    }

    @Test void refillingPartialOrderToOriginalQuantityRequiresNewSubmission() {
        for (int seed=0;seed<128;seed++) {
            boolean[] resize = {false};
            var maker = new Tournament.Entrant("resize",(m,i,b,bl,a,al,bq,aq) -> {
                resize[0] = bl > 0 && bl < 4;
                return new Quotes(bl > 0 ? b : m.ask()-1,0,4,0);
            },false);
            var result = Tournament.play(new Rules(seed,2,0,0,0,2,6,0,0),List.of(maker)).get(0);
            if (resize[0]) {
                assertEquals(2,result.submissions());
                assertEquals(0,result.retainedSides());
                return;
            }
        }
        fail("no partial fill in bounded seed range");
    }

    @Test void zeroDelayCancelAndPostOnlySubmissionFollowTheSameArrivalLottery() {
        // A 10,000 offer is visible before both step-1 decisions. The bidder can join at
        // 10,000 only if the ask withdrawal wins the ingress lottery and background permits it.
        var withdraw = new Tournament.Entrant("withdraw",(m,i,b,bl,a,al,bq,aq) ->
                m.step() == 0 ? new Quotes(0,10_000,0,1) : EMPTY, false);
        var bidder = new Tournament.Entrant("bidder",(m,i,b,bl,a,al,bq,aq) ->
                m.step() == 1 && m.ask() == 10_000 ? new Quotes(10_000,0,1,0) : EMPTY, false);
        for (int seed = 0; seed < 100; seed++) {
            var rules = new Rules(seed,2,0,0,0,3,1,0,0);
            var first = Tournament.play(rules,List.of(withdraw,bidder)).get(1);
            var second = Tournament.play(rules,List.of(bidder,withdraw)).get(0);
            if (first.quotedSteps() != second.quotedSteps()) {
                assertEquals(1,first.quotedSteps() + second.quotedSteps());
                assertEquals(1,first.rejects() + second.rejects());
                return;
            }
        }
        fail("zero-delay withdrawal always preempted a previously submitted message");
    }

    @Test void priorityLotsAndDepthLimitedCloseoutUseExactUnits() {
        Book book = new Book();
        book.submit(new Order(1,"a", Side.BUY,99,2));
        book.submit(new Order(2,"b", Side.BUY,100,3));
        book.submit(new Order(3,"c", Side.BUY,99,4));
        book.submit(new Order(4,"d", Side.BUY,99,5));
        assertEquals(5,book.ahead(3));
        book.submit(new Order(5,"e", Side.SELL,100,2));
        assertEquals(3,book.ahead(3));
        assertEquals(6,Tournament.liquidationCost(4,2,0));
        assertEquals(18,Tournament.liquidationCost(-4,2,3));
        assertEquals(0,Tournament.liquidationCost(0,2,3));
    }
}
