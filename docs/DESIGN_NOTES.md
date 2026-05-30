# Design Notes — the day-count conventions, precisely

The credibility of the whole exercise rests on the math being exactly right, so
the four conventions are pinned here with their exact rules and a table of
hand-computed, independently re-verified worked examples. These same examples are
the unit-test oracles in
[`ConventionUnitTest`](../tests/src/test/java/com/example/fixedincome/ConventionUnitTest.java)
(rows A–U). All accrued-interest figures use face = 1000, coupon = 5%.

## The conventions

**Day counting is start-inclusive, end-exclusive** for every convention:
`ChronoUnit.DAYS.between(start, end)` is the actual-day count, so accrual on a
zero-length period (settlement == accrual start) is exactly 0.

### 30/360 US (bond basis, 30U/360)
`days = 360·(Y2−Y1) + 30·(M2−M1) + (D2−D1)`, with an **ordered, conditional**
day adjustment:
1. if `D1 == 31` → `D1 = 30`;
2. if `D2 == 31` **and** `D1 == 30` (after step 1) → `D2 = 30`.

The `&& D1 == 30` guard is the only difference from **30E/360** (European), which
clamps `D2` to 30 unconditionally. There is **no** end-of-February adjustment in
this variant. Year fraction = `days / 360`.

### ACT/360
`actual days / 360`. Fixed 360 denominator, always — a full calendar year is
`365/360 ≈ 1.0139`, i.e. **> 1**. No day-of-month adjustments.

### ACT/365 Fixed
`actual days / 365`. Denominator is the constant **365 even in a leap year**; the
leap day is simply one extra day in the numerator. A leap-spanning year is
`366/365 ≈ 1.0027`, i.e. **> 1**.

### ACT/ACT (ISDA)
Split the period at each Jan 1; divide each fragment's days by **that** calendar
year's length (366 in a leap year, else 365, using the full Gregorian rule); sum
the fragments. A full calendar year always contributes exactly 1.0. This is the
one the legacy code got wrong: it used the start year's length for the entire span.

## Verified oracle table

| # | Convention | Start | End | Days | Year fraction | Accrued | Note |
|---|---|---|---|---:|---|---:|---|
| A | 30/360 | 2024-01-31 | 2024-07-31 | 180 | 0.5000000000 | 25.00 | both ends 31st; guard fires |
| B | 30/360 | 2024-02-28 | 2024-08-31 | 183 | 0.5083333333 | 25.42 | US-vs-Euro trap (30E would give 182) |
| C | 30/360 | 2024-08-31 | 2025-02-28 | 178 | 0.4944444444 | 24.72 | 31st start, Feb-28 end kept literal |
| D | 30/360 | 2024-02-29 | 2024-08-31 | 182 | 0.5055555556 | 25.28 | leap-day start; D1=29 so D2=31 kept |
| E | 30/360 | 2024-05-31 | 2024-06-30 | 30 | 0.0833333333 | 4.17 | one-month stub = 30 days |
| F | ACT/360 | 2024-01-15 | 2024-07-15 | 182 | 0.5055555556 | 25.28 | half-year spanning Feb 29 |
| G | ACT/360 | 2024-02-15 | 2024-03-15 | 29 | 0.0805555556 | 4.03 | Feb 29 inside interval |
| H | ACT/360 | 2023-12-15 | 2024-01-15 | 31 | 0.0861111111 | 4.31 | Dec→Jan boundary |
| I | ACT/360 | 2024-12-31 | 2025-01-31 | 31 | 0.0861111111 | 4.31 | day-31 across year-end, no capping |
| J | ACT/360 | 2023-02-28 | 2024-02-28 | 365 | 1.0138888889 | 50.69 | full year, fraction > 1 |
| K | ACT/365 | 2023-01-01 | 2023-07-01 | 181 | 0.4958904110 | 24.79 | non-leap half-year |
| L | ACT/365 | 2023-12-01 | 2024-01-01 | 31 | 0.0849315068 | 4.25 | year-boundary crossing |
| M | ACT/365 | 2024-01-01 | 2025-01-01 | 366 | 1.0027397260 | 50.14 | leap-spanning year, denom stays 365 |
| N | ACT/365 | 2024-02-01 | 2024-03-01 | 29 | 0.0794520548 | 3.97 | leap Feb, denom still 365 |
| O | ACT/365 | 2023-06-15 | 2023-12-15 | 183 | 0.5013698630 | 25.07 | mid-year semiannual |
| P | ACT/ACT | 2023-12-15 | 2024-02-15 | 62 | 0.1695261621 | 8.48 | non-leap→leap straddle (17/365 + 45/366) |
| Q | ACT/ACT | 2024-12-15 | 2025-02-15 | 62 | 0.1697357587 | 8.49 | leap→non-leap straddle (17/366 + 45/365) |
| R | ACT/ACT | 2023-01-15 | 2023-07-15 | 181 | 0.4958904110 | 24.79 | single non-leap year |
| S | ACT/ACT | 2024-01-15 | 2024-07-15 | 182 | 0.4972677596 | 24.86 | single leap year |
| T | ACT/ACT | 2024-08-15 | 2025-02-15 | 184 | 0.5030690920 | 25.15 | leap-stub straddle (139/366 + 45/365) |
| U | ACT/ACT | 2023-11-01 | 2025-02-01 | 458 | 1.2520547945 | 62.60 | multi-year; interior 2024 contributes 1.0 |

Rows P, Q, T, U are exactly where the legacy ACT/ACT bug diverges from correct
behavior — and are among the 44 sanctioned deltas in
[`approved-deltas.csv`](../tests/src/test/resources/approved-deltas.csv).
