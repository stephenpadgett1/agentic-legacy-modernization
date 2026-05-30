# Step 3 — Port 30/360 US (the one with the guard)

Extract the 30/360 US (bond basis) branch into a `ThirtyThreeSixty` strategy.

The day-adjustment rule is **ordered and conditional**:

1. if `D1 == 31`, set `D1 = 30`;
2. if `D2 == 31` **and** `D1 == 30` (after step 1), set `D2 = 30`.

Then `days = 360*(Y2-Y1) + 30*(M2-M1) + (D2-D1)`.

The `&& D1 == 30` guard on step 2 is **load-bearing**: it is the only thing that
distinguishes 30/360 US from 30E/360 (European, which clamps `D2` to 30
unconditionally). Do not "simplify" the two `if`s into a single unconditional
`min(d, 30)` clamp — that silently changes the convention and the payment.

Gate: characterization must stay green. Watch the end-of-February rows
(e.g. 2024-02-28 → 2024-08-31 must be **183** days, not 182).
