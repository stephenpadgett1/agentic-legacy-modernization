# Step 2 — Extract the strategy interface; port the ACT conventions

Replace the legacy int if-else dispatch with the Strategy pattern. Define a
`DayCount` interface:

```java
int dayCount(LocalDate start, LocalDate end);          // start inclusive, end exclusive
BigDecimal yearFraction(LocalDate start, LocalDate end);
```

Implement the two easy conventions first, as separate immutable, stateless
classes under `conventions/`:

- **ACT/360** — actual days over a *fixed* 360 denominator.
- **ACT/365 Fixed** — actual days over a denominator that is **always 365**, even
  in a leap year. The leap day is one extra day in the numerator; it never
  changes the denominator.

Use `ChronoUnit.DAYS.between` for actual days. Compute the year fraction at high
working precision (do not round money here — that happens once, later). Keep
each class tiny and single-purpose.

Gate: the characterization suite must stay green.
