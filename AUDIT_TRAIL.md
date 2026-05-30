# Audit Trail

An auditable lineage for machine-written code: every modernization step ties to
the prompt that produced it and the gate that validated it. In a regulated shop
this is what lets you ship LLM-generated changes — you can show *what* was changed,
*why*, *which instruction drove it*, and *what proved it safe*.

## How to read this (honesty first)

This repo was built in a **single agentic session**, with an LLM
([`claude-opus-4-8`](https://www.anthropic.com)) as the primary developer of the
modernized module. The step sequence below is the modernization decomposed into
the ordered prompts that drive it — it is a faithful map of the work, not a
re-enactment with fabricated intermediate commits.

What is **literally real and reproducible** on the committed tree:

- the legacy module, the modernized module, and all three test tiers;
- the golden master (`./gradlew generateGoldenMaster` regenerates it byte-for-byte);
- the green baseline (`./gradlew test` → **552 passed, 0 failed**);
- every failure count in [`MODEL_TRUST_REPORT.md`](MODEL_TRUST_REPORT.md) (each is a
  real run of the suite against a one-line injected change);
- the replayable lineage: `python3 agentic-workflow/run_modernization.py`.

The prompts in [`agentic-workflow/prompts/`](agentic-workflow/prompts) are the real
instructions; the transcripts in [`agentic-workflow/transcript/`](agentic-workflow/transcript)
record what each step produced and the gate that validated it. Run
`python3 agentic-workflow/run_modernization.py --verify` to integrity-check that
the lineage is internally consistent (every prompt + transcript present, every step
gated, every referenced file on disk).

## The lineage

| Step | Prompt | What it produced | Gate | Result |
|---|---|---|---|---|
| 1 | [characterize](agentic-workflow/prompts/step-01-characterize.md) | `GoldenMasterGenerator` + `golden-master.csv` (512 rows) | `generateGoldenMaster` | 512 rows snapshotted |
| 2 | [act-strategies](agentic-workflow/prompts/step-02-act-strategies.md) | `DayCount`, `ActualThreeSixty`, `ActualThreeSixtyFive` | characterization | 514 green |
| 3 | [thirty360](agentic-workflow/prompts/step-03-thirty360.md) | `ThirtyThreeSixty` (+ **A/B model-trust demo**) | full suite | 552 green · Model B caught (19 red) |
| 4 | [java-time-records](agentic-workflow/prompts/step-04-java-time-records.md) | `BondTerms`, `AccrualPeriod`, `AccrualResult` | characterization | 514 green |
| 5 | [money-bigdecimal](agentic-workflow/prompts/step-05-money-bigdecimal.md) | `MoneyMath`, BigDecimal money (HALF_UP pinned) | characterization | 514 green |
| 6 | [enum-failfast](agentic-workflow/prompts/step-06-enum-failfast.md) | `DayCountConvention`, `UnknownConventionException` | characterization | 514 green |
| 7 | [actact-sanctioned-fix](agentic-workflow/prompts/step-07-actact-sanctioned-fix.md) | correct `ActualActualIsda` + `approved-deltas.csv` | full suite | 552 green · 44 sanctioned deltas |

## The governance gate (step 7)

The one behavior change in this modernization — fixing the ACT/ACT-ISDA leap-year
split — is also the clearest demonstration of the discipline:

1. The fix is correct, but it **changes 44 numbers** versus the frozen legacy
   snapshot.
2. The characterization suite **fails** on all 44 — a refactor is not allowed to
   change behavior silently.
3. Each of the 44 is reviewed and recorded in
   [`approved-deltas.csv`](tests/src/test/resources/approved-deltas.csv) with legacy
   value, corrected value, and justification.
4. The suite then passes — but only because the change is now **reviewed and
   allow-listed**, and it rejects any *other* divergence.

That allowlist is the audit artifact a control owner signs off on: it is the
complete, itemized record of every place behavior intentionally changed and why.

## Reproduce everything

```bash
./gradlew test                                   # 552 passed, 0 failed
./gradlew generateGoldenMaster                   # regenerate the contract from legacy
python3 agentic-workflow/run_modernization.py            # replay the lineage
python3 agentic-workflow/run_modernization.py --verify   # integrity-check it
python3 agentic-workflow/run_modernization.py --trust-demo
```
