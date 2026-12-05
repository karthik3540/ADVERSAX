package com.adversax.simulation;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** A validated, immutable exogenous path. Only the event loop receives this object. */
final class CsvTape {
    static final String HEADER = "step,bidWidth,askWidth,bidDepth,askDepth,signedSize,move,connected,priorityOffset";
    private final List<Tape.Interval> intervals;

    private CsvTape(List<Tape.Interval> intervals) { this.intervals = List.copyOf(intervals); }

    static CsvTape load(Path file) throws IOException {
        List<Tape.Interval> path = new ArrayList<>();
        try (BufferedReader input = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            if (!HEADER.equals(input.readLine())) throw new IllegalArgumentException("invalid tape header, expected " + HEADER);
            String row;
            while ((row = input.readLine()) != null) {
                int step = path.size();
                if (step >= 1_000_000) throw new IllegalArgumentException("tape exceeds 1000000 steps");
                String[] fields = row.split(",", -1);
                if (fields.length != 9) throw invalid(step, "expected nine fields");
                number(fields[0], step, "step", step, step);
                int bidWidth = number(fields[1], step, "bidWidth", 2, 5);
                int askWidth = number(fields[2], step, "askWidth", 2, 5);
                int bidDepth = number(fields[3], step, "bidDepth", 1, 8);
                int askDepth = number(fields[4], step, "askDepth", 1, 8);
                int signedSize = number(fields[5], step, "signedSize", -11, 11);
                if (signedSize == 0) throw invalid(step, "signedSize must specify buy or sell flow");
                int move = number(fields[6], step, "move", -59, 59);
                boolean connected = switch (fields[7].strip()) {
                    case "true" -> true;
                    case "false" -> false;
                    default -> throw invalid(step, "connected must be true or false");
                };
                int priorityOffset = number(fields[8], step, "priorityOffset", 1, 4);
                path.add(new Tape.Interval(bidWidth, askWidth, bidDepth, askDepth, signedSize,
                        move, connected, priorityOffset));
            }
        }
        if (path.isEmpty()) throw new IllegalArgumentException("empty tape");
        return new CsvTape(path);
    }

    int steps() { return intervals.size(); }
    Tape.Interval at(int step) { return intervals.get(step); }

    private static int number(String token, int step, String field, int min, int max) {
        int value;
        try {
            value = Integer.parseInt(token.strip());
        } catch (NumberFormatException error) {
            throw invalid(step, field + " must be a base-10 integer");
        }
        if (value < min || value > max) throw invalid(step, field + " must be in [" + min + ", " + max + "]");
        return value;
    }

    private static IllegalArgumentException invalid(int step, String message) {
        return new IllegalArgumentException("tape line " + (step + 2) + ": " + message);
    }
}
