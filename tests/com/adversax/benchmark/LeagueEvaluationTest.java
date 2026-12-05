package com.adversax.benchmark;

import org.junit.jupiter.api.Test;
import java.io.StringWriter;
import java.util.HashSet;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class LeagueEvaluationTest {
    @Test void worldsAreDisjointAndJointStressAppearsOnlyInFinalSplit() {
        var seen = new HashSet<Long>();
        for (int split=0; split<3; split++) {
            for (int i=0;i<40;i++) {
                var w = LeagueEvaluation.world(split,i);
                assertEquals(w,LeagueEvaluation.world(split,i));
                assertTrue(seen.add(w.rules().seed()));
                assertEquals(split==2 && i%2==1, !w.family().equals("mixed"));
                if (split<2) assertTrue(w.rules().volatility()<=3 && w.rules().fee()<=1);
                assertEquals(w.peers().size(),new HashSet<>(w.peers()).size());
            }
        }
    }
    @Test void summaryKeepsDownsideAndDisqualifiesRiskBreach() {
        var rows = List.of(new LeagueEvaluation.Trial(0,40,0,1,3,2,3,30,0),
                new LeagueEvaluation.Trial(1,-100,1,5,110,7,-2,40,1));
        var s = LeagueEvaluation.stats(rows);
        assertEquals(-30,s.median()); assertEquals(-100,s.tail());
        assertEquals(110,s.worstDrawdown()); assertEquals(7,s.peakInventory());
        assertFalse(s.eligible());
    }
    @Test void pairedSchedulesRotateEachCandidateThroughEverySeat() throws Exception {
        var text = new StringWriter();
        var rows = LeagueEvaluation.runSplit(0,"test",1,List.of("fixed","inventory"),text);
        int expected = 1+LeagueEvaluation.world(0,0).peers().size();
        assertEquals(expected,rows.get("fixed").size());
        assertEquals(expected,rows.get("inventory").size());
        for (String line : text.toString().lines().toList()) {
            String[] c = line.split(",");
            assertEquals(c[13],c[11].split("\\|")[Integer.parseInt(c[12])]);
        }
    }
}
