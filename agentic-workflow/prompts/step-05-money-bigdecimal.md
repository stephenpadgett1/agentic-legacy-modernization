# Step 5 — BigDecimal money, with one rounding boundary

Replace the legacy raw-`double` money math (`faceValue * couponRate *
yearFraction`, then `Math.round(x*100)/100`) with `BigDecimal`, centralized in a
single `MoneyMath.roundMoney` boundary.

Two hazards to avoid:

1. **Constructing BigDecimals from doubles.** Use `BigDecimal.valueOf(d)`, never
   `new BigDecimal(d)` — the latter captures binary-float noise
   (`new BigDecimal(0.05)` = `0.05000000000000000277...`) that biases rounding.
2. **The rounding mode.** Do **not** switch to `HALF_EVEN` just because it is the
   "correct" finance default. The legacy contract is `Math.round`, i.e.
   **HALF_UP**. Changing it would alter the paid amount on half-cent boundaries
   and break behavioral equivalence. Pin HALF_UP and leave a comment; any move
   to HALF_EVEN is a separate, sanctioned change.

Gate: characterization stays green.
