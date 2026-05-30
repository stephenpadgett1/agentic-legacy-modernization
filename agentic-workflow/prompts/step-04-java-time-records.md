# Step 4 — Kill java.util.Date/Calendar and the mutable public fields

Replace the legacy `java.util.Date` / `Calendar` plumbing and the public mutable
input/output fields with immutable `java.time` value types:

- `BondTerms(faceValue, couponRate)` — the bond economics.
- `AccrualPeriod(LocalDate start, LocalDate end)` — validate `end >= start`.
- `AccrualResult(int dayCount, BigDecimal yearFraction, BigDecimal amount)` —
  results returned, never stashed in shared static fields.

`LocalDate` is 1-based on months (no `Calendar.MONTH` 0-based footgun) and has no
time-zone/DST ambiguity for calendar-day math. Add validating compact
constructors. No shared mutable state anywhere.

Gate: characterization stays green.
