# Thin-market safeguard experiment

## Decision registered before running the worlds

The incumbent is v2-no-spread. Two optional overlays use the same base prices. After at least two previously filled intervals on a side have matured at a strictly later public midpoint, the mild candidate reduces that side to at most two lots in a thin, volatile book when its recent signed fill markouts are negative and pressure or inventory favors reducing risk. The firm candidate caps it at one lot. Thresholds and candidate widths remain fixed through confirmation.

Every world runs 300 intervals and four participants. Rotate the focal strategy through every seat against the same shuffled roster, replacing only that seat between comparisons. Development uses 12 worlds per family, validation uses 16, and confirmation uses 32. The venue seed is split base (7,310,000, 7,320,000, 7,330,000) plus family offset (0 ordinary, 200 thin-informed) plus index. A separately seeded stream chooses rules and opponents. Hold the final range until writing the validation decision. The competition-grade success claim requires new data and official venue specifications.

| Family | Synthetic composition |
|---|---|
| Ordinary | Depth 5–12 lots per level, volatility 1–3, informed arrivals 10–42%, sweep limit 3–7, fee 0–1, submit and cancel delays 0–2. |
| Thin-informed | Depth 1–3 lots, volatility 3–7, informed arrivals 58–89%, sweep limit 2–6, fee 0–1, submit delay 0–2, cancel delay 1–3. |

The opponent pool is fixed, inventory, AS, flow, volatility, adaptive and v2-no-spread. Draw three distinct peers, including the possibility of a peer using the incumbent. Venue draws and scheduling are common to matched policies. The paired unit is a world, averaging four seat rotations first. Net means fully costed terminal liquidation. The downside metric is the mean of the lowest 20% of world net outcomes (round count upward). Interval estimates use a 2,000-replicate seeded paired-world percentile bootstrap.

Development ranks mild and firm by mean thin-market net advantage among candidates that average at least 80% of incumbent fills on ordinary worlds, 55% on thin worlds and zero risk violations in both families. Prefer mild on a tie. Validation tests only the locked development choice. On both validation and confirmation require:

* Ordinary mean paired net delta ≥ −25 tick-lots per 300 steps with lower 95% endpoint ≥ −60.
* Thin mean paired net delta > 0, lower 95% endpoint > 0, and improvement of the worst-quintile mean.
* Mean filled lots at least 80% of incumbent in ordinary markets and 55% in thin markets. At least 90% of worlds in each family have focal fills.
* Zero risk violations. Maximum thin-world drawdown over all seats ≤ 105% of incumbent maximum.

If development has no eligible candidate the incumbent stays locked. Run the mild overlay as a labeled diagnostic. Record the validation decision on disk before evaluating final worlds. A validation failure locks the incumbent and preserves the selected overlay only as a prespecified diagnostic. Final results do not guide another change on these seeds. All thresholds express local engineering preferences.
