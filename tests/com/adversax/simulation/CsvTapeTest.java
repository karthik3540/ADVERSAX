package com.adversax.simulation;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CsvTapeTest {
    @TempDir Path dir;

    @Test void fixtureMatchesManualRoundTripAndShortCloseout() throws Exception {
        CsvTape tape = CsvTape.load(Path.of("config/hand-settlement.csv"));
        Config config = Config.sample().withRun(37, tape.steps(), "normal", "fixed", 2);
        Result result = Simulation.replay(config, tape::at);
        assertEquals(result, Simulation.replay(config, tape::at));
        assertEquals(3, tape.steps());
        assertEquals(5, result.filledLots());
        assertEquals(-1, result.inventory());
        assertEquals(1_010_008, result.cash());
        assertEquals(10_001, result.mark());
        assertEquals(7, result.pnl());
        assertEquals(3, result.liquidationPnl());
        assertEquals(7, result.signedMarkout());
        assertEquals(10, result.spreadCapture());
    }

    @Test void rejectsGapsDuplicatesAndInvalidMarketInputs() throws Exception {
        String valid = "0,2,5,1,8,-11,-59,true,4";
        for (String row : new String[]{"", valid + "\n" + valid, "2,2,5,1,8,-11,-59,true,4",
                "0,0,5,1,8,-11,-59,true,4", "0,2,5,0,8,-11,-59,true,4",
                "0,2,5,1,8,0,-59,true,4", "0,2,5,1,8,-12,-59,true,4",
                "0,2,5,1,8,-11,-60,true,4", "0,2,5,1,8,-11,-59,no,4",
                "0,2,5,1,8,-11,-59,true,5", "0,2,5,1,8,-11,-59,true,4,",
                "0,2,5,1,8,-11,-59,true,4294967296", "0,2,5,1,8,-11,-59,true,"}) {
            Path malformed = dir.resolve("bad.csv");
            Files.writeString(malformed, CsvTape.HEADER + "\n" + row);
            assertThrows(IllegalArgumentException.class, () -> CsvTape.load(malformed), row);
        }
        Path wrongHeader = dir.resolve("wrong.csv");
        Files.writeString(wrongHeader, "bid,ask\n0,1\n");
        assertThrows(IllegalArgumentException.class, () -> CsvTape.load(wrongHeader));
    }
}
