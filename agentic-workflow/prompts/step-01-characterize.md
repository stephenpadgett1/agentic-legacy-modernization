# Step 1 — Characterize before touching anything

You are modernizing `legacy/.../AccruedInterestCalculator.java` (a god-method
bond accrued-interest calculator over 30/360, ACT/360, ACT/365, ACT/ACT). Money
is on the line, so **before any refactor**, capture the legacy behavior as a
golden master.

Write `GoldenMasterGenerator` that runs the **legacy** code over a deterministic
input grid and snapshots, per row, the day count, year fraction, and accrued
interest (rounded to cents) to `golden-master.csv`.

Requirements:
- Cover the traps on purpose: day-31 / end-of-February 30/360 cases, leap-day
  spans, year-boundary straddles, multi-year spans, full standard periods,
  short stubs, and a zero-length period.
- Make it reproducible: the legacy code reads `Calendar` fields and does
  millis/86400000 day math, so pin the JVM default timezone to **UTC** and build
  every `Date` at UTC midnight, or daylight saving will silently drop a day.
- This CSV is the contract the refactor must not break. Commit it.
