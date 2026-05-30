# Model Trust Report

> Where an LLM refactoring this code went wrong, and exactly how the harness
> caught it. This is the point of the repo: making *judgment about model
> trustworthiness* mechanical instead of relying on a careful reviewer's eyeballs.

Each row below is a **real run.** The bug was applied to the finished engine and
the full suite (`./gradlew test`, 552 tests) was executed; the failure counts are
what the harness actually produced. Reproduce any of them by making the one-line
change described and running the suite. The clean baseline is **552 passed, 0
failed.**

| # | Injected change (a plausible "improvement") | Convention | How the harness caught it | Failures |
|---|---|---|---|---:|
| 1 | Collapse the 30/360 day rule to an unconditional `min(d,30)` clamp — drops the `&& d1 == 30` guard | 30/360 US | 16 golden-master rows + 3 unit tests (oracles B, D, the guard test) | **19** |
| 2 | "Leap-correct" the ACT/365 **Fixed** denominator to 366 in leap years | ACT/365 | 64 golden-master rows + 2 oracles (M, N) + the additivity **property** test | **67** |
| 3 | Build `BigDecimal` money from `double` via `new BigDecimal(d)` instead of `valueOf` | all (money) | 1 targeted precision unit test — **the 512-row golden master did not catch it** | **1** |
| 4 | Apply the *correct* ACT/ACT fix without recording it as a sanctioned delta | ACT/ACT | 44 golden-master rows + the equivalence-summary assertion | **45** |

---

## 1. The headline: 30/360 US → 30E/360 (one deleted boolean)

This is the [A/B model-trust demo](agentic-workflow/run_modernization.py) (`python3
agentic-workflow/run_modernization.py --trust-demo`). Two candidate refactors of
the same branch:

```java
// Model A (stronger) — keeps the ordered, conditional rule
if (d1 == 31)             d1 = 30;
if (d2 == 31 && d1 == 30) d2 = 30;     // ← the guard

// Model B (weaker) — "simplifies" to a clean-looking clamp
d1 = Math.min(d1, 30);
d2 = Math.min(d2, 30);                  // ← silently 30E/360
```

The `&& d1 == 30` guard is the *only* thing distinguishing 30/360 US (US corporate
bond basis) from 30E/360 (European). Model B's version reads like a tidier way to
say "cap the day at 30." It compiles, it passes a glance in code review, and it is
**wrong on a large fraction of real bond inputs** — any period whose start day is
< 30 and whose end day is the 31st.

- **Model A:** `552 passed, 0 failed.` ✓
- **Model B:** `533 passed, 19 failed.` ✗ — concretely, `2024-02-28 → 2024-08-31`
  goes **183 → 182 days**, accrued **$25.42 → $25.28** at 1000 par / 5%. One day of
  interest per affected coupon, on every bond that hits this date shape.

No human reviewer reliably eyeballs that. **One golden-master row does, every
time.** That is the trade the harness makes: it converts "is this model output
trustworthy?" from a judgment call into a test result.

## 2. ACT/365 Fixed denominator "correction" — caught three independent ways

A model splitting the copy-pasted ACT branches into strategy classes "helpfully"
makes the ACT/365 denominator 366 in leap years — conflating ACT/365 **Fixed**
(denominator always 365; the leap day is one extra day in the *numerator*) with a
year-aware convention.

What makes this one instructive is that **three different tiers of test caught it
independently**:

- **Characterization** (64 rows): every ACT/365 row whose start year is a leap year.
- **Oracles** (M, N): the hand-verified leap-year rows — `2024-01-01 → 2025-01-01`
  must be `366/365 = 1.0027...`, not `1.0`.
- **A property** (`additiveForActThreeSixtyAndActThreeSixtyFive`): a constant
  denominator is what *makes* ACT/365 additive across a split date. Make the
  denominator year-dependent and additivity breaks — so the property fails on
  inputs no fixed example covers. The property test found the bug without ever
  being told what the "right" number was.

## 3. The precision bug the golden master *missed* (and why that's the point)

`new BigDecimal(0.05)` is `0.05000000000000000277...`. Substituting it for
`BigDecimal.valueOf(0.05)` is the textbook float-to-BigDecimal refactor bug.

Result: **1 failure** — only the targeted precision unit test. **Zero** of the 512
characterization rows flipped, because on this particular grid the binary drift
never crossed a half-cent rounding boundary.

This is the most important row in the table. A characterization suite is
**necessary but not sufficient**: it proves you didn't change behavior *on the
inputs you sampled*, and a precision bug can hide between the samples. Catching
this class needs a purpose-built unit test calibrated to the failure mode (a
half-cent boundary), not more golden-master rows. Knowing which guarantee each
test tier gives you — and where it stops — is the actual senior skill here.

## 4. A correct fix is still a behavior change — governance, not silence

The ACT/ACT-ISDA fix in [step 7](agentic-workflow/prompts/step-07-actact-sanctioned-fix.md)
is genuinely correct (the legacy code used the start year's length for the whole
span; the ISDA rule splits at each Jan 1). But a behavior-preserving refactor must
**never silently change a number**, even to a better one.

So the fix is gated by governance. Applying it makes the characterization suite
flag **44** ACT/ACT rows. Those 44 are reviewed one by one and recorded in
[`approved-deltas.csv`](tests/src/test/resources/approved-deltas.csv) with the
legacy value, the corrected value, and a justification. The suite then permits
divergence **only** for allow-listed rows, **only** to the reviewed value.

Proof the gate is real: empty the allowlist and the suite goes **44 red** again
(`approved-deltas.csv` → header only, then `./gradlew test`). The bug fix cannot
reach `main` as an unreviewed behavior change.

---

## Where I did *not* let the LLM decide

A few decisions were pinned by hand because the "obviously better" modern choice
would have silently changed the money:

- **Rounding mode = HALF_UP, not HALF_EVEN.** Banker's rounding (HALF_EVEN) is the
  textbook finance default and the natural modern pick. But the legacy contract is
  `Math.round`, i.e. HALF_UP, and switching would change the paid amount on every
  half-cent boundary. HALF_UP is pinned in one place
  ([`MoneyMath`](modernized/src/main/java/com/example/fixedincome/MoneyMath.java));
  any move to HALF_EVEN is a separate, sanctioned change — not a refactor.
- **ACT/365 denominator stays 365 in leap years**, by definition of *Fixed* — see bug #2.
- **The latent ACT/ACT bug was not "fixed while I was in there."** It was preserved
  through the refactor, then fixed as its own reviewed, allow-listed change (#4).
- **Unknown conventions throw** instead of falling back to a default branch — the
  legacy silent fallback is exactly how a buggy code path stays alive for years.

## Honesty notes

- The four injected bugs are a deliberate **fault-injection** validation of the
  harness (like mutation testing), not organic mistakes captured by accident. The
  *failure counts are real* — each was run through the actual suite — and every one
  is reproducible from the one-line change described.
- The A/B "Model A / Model B" labels denote a stronger vs. a weaker model's typical
  output on this branch; both candidates were authored and run through the gate
  here. `run_modernization.py --live trust` re-runs the step against a live model
  via the Anthropic API (needs `ANTHROPIC_API_KEY`).
- All data is public/synthetic. No client or proprietary material is involved.
