# Step 7 — Fix ACT/ACT-ISDA correctly, as a *sanctioned* change

The legacy ACT/ACT divides the whole span by a single year length chosen from the
**start year only** (`days / (isLeap(startYear) ? 366 : 365)`), with a TODO
admitting it's wrong across leap-year boundaries. Implement it correctly in
`ActualActualIsda`: split the period at each Jan 1 and weight each fragment by
**its own** year's length (366 in a leap year, else 365), using the full
Gregorian rule (`Year.length()`), then sum.

This is a genuine bug fix, so it **changes behavior** — and a behavior-preserving
refactor must never silently change a number. Handle it with governance:

1. Implement the fix.
2. The characterization suite will now flag every ACT/ACT row that straddles a
   year boundary as divergent. **Review each one.**
3. Record the reviewed divergences in `approved-deltas.csv` (legacy value,
   corrected value, justification). The suite permits divergence **only** for
   allow-listed rows, and only to the corrected value.

Gate: full suite green, with exactly the approved deltas and nothing else.
