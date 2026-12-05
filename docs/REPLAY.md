# Replaying an external market path

From the project root, build the jar with the Maven wrapper, then run:

```sh
java -cp target/adversax-1.0.0.jar com.adversax.simulation.Replay config/hand-settlement.csv
```

Optional positional arguments after the CSV are strategy name, half-spread, scenario and seed, in that order. Defaults are fixed, 2, normal and 42. CSV rows determine the run length and the entire exogenous path. A seed selects rival parameters in competitive mode. Latency mode retains its scheduled cancellation delays. All other account and risk settings come from the sample configuration.

Supply a UTF-8 file with the exact first row below. Each subsequent line is one interval, in strictly increasing step order beginning at zero. The parser validates the full tape before the run and caps input at one million intervals.

```csv
step,bidWidth,askWidth,bidDepth,askDepth,signedSize,move,connected,priorityOffset
```

| Field | Accepted values and meaning |
|---|---|
| bidWidth, askWidth | Each is 2–5 ticks from the opening reference mark for external liquidity. |
| bidDepth, askDepth | Each is 1–8 lots available at the respective external price. |
| signedSize | 1–11 for a buy, or −11 to −1 for a sell. Residual unfilled taker quantity expires. |
| move | −59 to +59 ticks at the end of the interval. The mark starts at 10,000 and the engine clamps it to [1,000, 1,000,000]. |
| connected | Lowercase true or false. A disconnect suppresses new external liquidity and focal quotes. Existing in-flight orders can still trade. |
| priorityOffset | Integer 1–4. In competitive mode the parity of step plus offset controls which participant posts first. |

The fixture sells three lots at 10,002, buys two at 9,999, then encounters a disconnect. Cash is 1,010,008 and inventory is −1 lot. At the final mark of 10,001 the gain is 7 tick-lots. Covering the last lot at a four-tick half-spread leaves 3 tick-lots after modeled liquidation. The fixture has zero fees. Replaying market inputs still lets alternative strategies produce different fills.
