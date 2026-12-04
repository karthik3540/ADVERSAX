package com.adversax.simulation;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SimulationTest {
    @Test void deterministicReplayAndFinancialIdentity() {
        Config config = Config.sample();
        Result result = Simulation.run(config);
        assertEquals(result, Simulation.run(config, ns -> assertTrue(ns >= 0)));
        assertTrue(result.filledLots() > 0);
        assertTrue(result.filledLots() <= result.submittedLots());
        assertEquals(result.cash() + result.mark()*result.inventory() - config.cash(),result.pnl());
        assertEquals(result.filledLots(),result.markoutLots());
    }
    @Test void scenariosStayWithinInventoryLimitAndChargeEveryLot() {
        for (String scenario : new String[]{"normal","toxic","shock","thin","latency","competitive"}) {
            for (long seed = 0; seed < 6; seed++) {
                var config = new Config(seed,300,scenario,"fixed",2,3,7,100000,1,2,1000);
                Result r = Simulation.run(config);
                assertTrue(r.peakInventory() <= config.limit());
                assertTrue(r.cash() >= 0);
                assertEquals(r.filledLots(),r.fees());
                assertTrue(r.liquidationPnl() <= r.pnl());
                assertTrue(r.drawdown() >= 0);
            }
        }
    }
    @Test void noQuotesWithoutPublicDepthAndKillSwitchWithdraws() {
        assertEquals(0, Simulation.run(Config.sample().withRun(1,3,"thin","fixed",2)).submittedLots());
        Config c = new Config(1,200,"toxic","fixed",1,2,10,100000,10,0,1);
        Result r = Simulation.run(c);
        assertTrue(r.halted());
        assertTrue(r.quotedSteps() < c.steps());
    }
    @Test void latentTapeIndependentOfStrategy() {
        Config base = Config.sample();
        assertEquals(Simulation.run(base).mark(), Simulation.run(base.withRun(base.seed(),base.steps(),"normal","inventory",1)).mark());
    }
}
