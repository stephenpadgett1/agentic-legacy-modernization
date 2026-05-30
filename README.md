# Agentic Legacy Modernization, Done Safely

[![CI](https://github.com/stephenpadgett1/agentic-legacy-modernization/actions/workflows/ci.yml/badge.svg)](https://github.com/stephenpadgett1/agentic-legacy-modernization/actions/workflows/ci.yml)

An LLM was the **primary developer** that modernized a complex, money-critical
legacy Java module — a bond **accrued-interest / day-count calculator** (30/360,
ACT/360, ACT/365, ACT/ACT-ISDA). The interesting part isn't the refactor. It's the
**safety net that proves behavioral equivalence** and the **discipline that
documents where the model could not be trusted** — the work that makes
LLM-generated code shippable in regulated finance, where a wrong day-count pays the
wrong amount.

```
Results — reproducible on a fresh clone (./gradlew test)
  552 tests green
  behavioral equivalence proven across 512 inputs   (468 identical · 44 reviewed, sanctioned deltas)
  4 realistic model-introduced bugs caught before merge   (see MODEL_TRUST_REPORT.md)
  legacy 304 LOC across 2 god-objects  →  modernized 470 LOC across 13 small, single-purpose files
```

> **Read these two files first — they carry the weight:**
> [`MODEL_TRUST_REPORT.md`](MODEL_TRUST_REPORT.md) (where the model got it wrong and
> how the harness caught it) and [`AUDIT_TRAIL.md`](AUDIT_TRAIL.md) (the
> prompt → change → gate lineage).

## The story in one paragraph

Modernizing money code with an LLM is easy to do and dangerous to trust. So the
workflow leads with risk, not with the refactor: **(1) characterize** the legacy
behavior into a golden master *before touching it*; **(2) modernize** through an
[agentic workflow](agentic-workflow/) whose prompts and transcripts live in the
repo, so "LLM-as-primary-dev" is *evidenced, not asserted*; **(3) gate** every step
on behavioral equivalence plus property-based and unit tests; **(4) govern**
intentional behavior changes through a reviewed allowlist; and **(5)** document
every place the model produced plausible, wrong code — and exactly which test tier
caught it.

## What the model got wrong (the one example to read)

A model splitting the 30/360 branch into a strategy class "simplified" the
end-of-month rule into a clean-looking clamp:

```java
//  LLM's "cleaner" version (Model B)          //  Correct 30/360 US (Model A)
d1 = Math.min(d1, 30);                          if (d1 == 31)             d1 = 30;
d2 = Math.min(d2, 30);                          if (d2 == 31 && d1 == 30) d2 = 30;
```

Dropping the `&& d1 == 30` guard silently turns **30/360 US into 30E/360**. It
compiles, it passes code review, and it is wrong on a huge class of bonds:
`2024-02-28 → 2024-08-31` goes **183 → 182 days**, accrued **$25.42 → $25.28** at
1000 par / 5% — one day of interest per coupon. A human reviewer won't reliably
catch it. **One golden-master row does, every time:** the change fails 19 tests
instantly. That is the whole thesis — the harness turns "can this model output be trusted?" into a test result. Three more caught bugs (incl. one the golden master
*missed*, and why) are in [`MODEL_TRUST_REPORT.md`](MODEL_TRUST_REPORT.md).

## Before / after

```java
// LEGACY — one ~113-line god-method, mutable public fields + shared static
// scratch, java.util.Calendar (0-based months), raw double money, an int
// if-else dispatch, a silent default branch, and a "TODO this is wrong for
// leap years" ACT/ACT bug.  (legacy/.../AccruedInterestCalculator.java)
public double computeAccruedInterest(String convention) {
    ...
    if (conv == 0) { /* 30/360 */ } else if (conv == 1) { /* ACT/360 */ }
    else if (conv == 3) {
        long actual = (endDate.getTime() - startDate.getTime()) / 86400000L;
        int denom = isLeapYear(y1) ? 366 : 365;   // TODO: wrong across year boundaries
        yearFraction = actual / (double) denom;
    } else { /* unknown -> default 30/360 clone with a missing guard */ }
    return Math.round(faceValue * couponRate * yearFraction * 100.0) / 100.0;
}
```

```java
// MODERNIZED — Strategy pattern, one tiny class per convention, java.time,
// BigDecimal money with a single pinned rounding boundary, immutable records,
// a fail-fast enum.  (modernized/.../conventions/ActualActualIsda.java)
public BigDecimal yearFraction(LocalDate start, LocalDate end) {
    BigDecimal sum = BigDecimal.ZERO;
    LocalDate cursor = start;
    while (cursor.isBefore(end)) {                          // split at each Jan 1
        LocalDate nextYearStart = LocalDate.of(cursor.getYear() + 1, 1, 1);
        LocalDate segmentEnd = end.isBefore(nextYearStart) ? end : nextYearStart;
        long days = ChronoUnit.DAYS.between(cursor, segmentEnd);
        int yearLength = Year.of(cursor.getYear()).length();   // 365 or 366
        sum = sum.add(BigDecimal.valueOf(days)
                .divide(BigDecimal.valueOf(yearLength), FRACTION_SCALE, FRACTION_ROUNDING));
        cursor = segmentEnd;
    }
    return sum;
}
```

## Where the LLM was not given the decision

The money-rounding mode is pinned to **HALF_UP by hand**, in one place
([`MoneyMath`](modernized/src/main/java/com/example/fixedincome/MoneyMath.java)).
HALF_EVEN (banker's rounding) is the "correct" modern default and the model reaches
for it — but it would silently change the paid amount on every half-cent boundary
versus the legacy `Math.round` contract. Behavioral equivalence wins; a move to
HALF_EVEN would be a separate, sanctioned change, never smuggled into a refactor.

## How the safety net is built

Three test tiers, each catching a class the others can't (`tests/`):

- **Characterization** — the modernized engine must reproduce the frozen legacy
  golden-master across all 512 inputs, *except* rows in
  [`approved-deltas.csv`](tests/src/test/resources/approved-deltas.csv) (the 44
  reviewed, sanctioned ACT/ACT bug-fixes). This is behavioral equivalence with an
  auditable exception list.
- **Property-based** (jqwik) — implementation-independent invariants: zero accrual
  on the issue date, ACT/365 ≤ ACT/360 for the same span, additivity across a split
  date, a full ACT/ACT calendar year = exactly 1.0. These catch bugs no fixed
  example covers — one of them independently caught injected bug #2.
- **Unit** — 21 day-count **oracles** (hand-computed *and* independently
  re-verified before being pinned), plus fail-fast and precision edge cases.

The golden master is generated *from the legacy code* (`./gradlew
generateGoldenMaster`) — it is the contract, committed and regenerable.

## Repo structure

```
README.md                     ← you are here
MODEL_TRUST_REPORT.md         ← where the model failed + how it was caught (the differentiator)
AUDIT_TRAIL.md                ← prompt → change → gate lineage
legacy/                       ← the original crufty module (2 god-objects, ~304 LOC)
modernized/                   ← refactored Java 17 (13 small files): strategies, records, enum, BigDecimal
agentic-workflow/
  prompts/                    ← the real prompts, one per modernization step
  transcript/                 ← what each step produced + its gate result
  run_modernization.py        ← the "agent": replay the lineage (--replay/--verify/--trust-demo/--live)
tests/
  .../GoldenMasterCharacterizationTest.java   ← behavioral equivalence + the allowlist
  .../AccrualPropertyTest.java                ← jqwik invariants
  .../ConventionUnitTest.java                 ← hand-verified oracles + edge cases
  .../resources/golden-master.csv             ← the frozen contract (512 rows)
  .../resources/approved-deltas.csv           ← the 44 sanctioned, reviewed deltas
.github/workflows/ci.yml      ← runs all three tiers on every push
docs/DESIGN_NOTES.md          ← the day-count conventions, precisely, with worked oracles
```

## Quick start

```bash
# Tests (JDK 21 toolchain auto-provisioned by Gradle; only a JVM needed to bootstrap)
./gradlew test                 # 552 passed, 0 failed

# Watch the LLM-driven modernization replay (stdlib Python, no key, offline)
python3 agentic-workflow/run_modernization.py            # the lineage
python3 agentic-workflow/run_modernization.py --trust-demo   # the A/B model-trust comparison
python3 agentic-workflow/run_modernization.py --verify       # integrity-check the lineage

# Regenerate the behavioral contract from the legacy code
./gradlew generateGoldenMaster
```

## Why this maps to the work

| Requirement | Demonstrated by |
|---|---|
| LLMs as a primary dev interface (not autocomplete) | [`agentic-workflow/`](agentic-workflow/) — committed prompts + replayable transcripts |
| Modernize legacy systems | the entire premise: a 304-LOC god-object → 13 small, tested files |
| Validate & harden AI-generated code to production standards | characterization + property + unit tiers, CI on every push |
| Risk-aware, regulated domain | capital-markets day-count math · behavioral-equivalence discipline · audit trail |
| Sound judgment on model trustworthiness | [`MODEL_TRUST_REPORT.md`](MODEL_TRUST_REPORT.md) + the A/B model comparison |
| Mature CI/CD + automated testing | GitHub Actions, three test tiers, a regenerable golden master |
| Java / JVM fluency | legacy Java 8 → modernized Java 17, idiomatic strategies/records/enums |

All data is public/synthetic. No client or proprietary material is involved.
MIT licensed.
