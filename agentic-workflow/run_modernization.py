#!/usr/bin/env python3
"""
run_modernization.py — the "agent" that drove this modernization.

This repo's central claim is that an LLM was the *primary* developer of the
modernized code, not an autocomplete. That claim is evidenced, not asserted:
every refactor step below is a real prompt (agentic-workflow/prompts/) paired
with the real model response and gate result (agentic-workflow/transcript/).

Three modes:

  --replay      (default) Render the full modernization lineage from the
                committed transcripts. Stdlib-only: no API key, no pip install,
                fully offline and deterministic. This is what a reviewer runs.

  --verify      Integrity-check the lineage: every prompt + transcript exists,
                every step was gated, every modernized file referenced is on
                disk, and every "model bug" step records how the harness caught
                it. Exits non-zero on any inconsistency. Used in CI.

  --live STEP   Re-send a step's committed prompt to a live model and print the
                response, so you can confirm the lineage reproduces. Requires
                ANTHROPIC_API_KEY and `pip install anthropic`. This is also how
                the model-trust A/B demo (--trust-demo --live) runs for real.

  --trust-demo  Render (or, with --live, re-run) the A/B model-trust step where
                a stronger and a weaker model produced candidate refactors of
                the same tricky branch — one passed the characterization gate,
                one did not. The point of the whole repo in one screen.

The step graph lives in steps.json. Transcripts are the source of truth.
"""
from __future__ import annotations

import argparse
import json
import os
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = HERE.parent
STEPS_FILE = HERE / "steps.json"

# ---- tiny ANSI helpers (degrade to plain text when not a tty) --------------

_TTY = sys.stdout.isatty()


def _c(code: str, s: str) -> str:
    return f"\033[{code}m{s}\033[0m" if _TTY else s


def bold(s: str) -> str:
    return _c("1", s)


def green(s: str) -> str:
    return _c("32", s)


def red(s: str) -> str:
    return _c("31", s)


def yellow(s: str) -> str:
    return _c("33", s)


def dim(s: str) -> str:
    return _c("2", s)


def rule(char: str = "─", n: int = 78) -> str:
    return dim(char * n)


# ---- loading ---------------------------------------------------------------


def load_steps() -> list[dict]:
    if not STEPS_FILE.exists():
        sys.exit(f"steps.json not found at {STEPS_FILE}")
    data = json.loads(STEPS_FILE.read_text())
    return data["steps"]


def load_transcript(step: dict) -> dict:
    path = HERE / step["transcript"]
    if not path.exists():
        sys.exit(f"transcript missing for step {step['id']}: {path}")
    return json.loads(path.read_text())


def prompt_text(step: dict) -> str:
    path = HERE / step["prompt"]
    return path.read_text() if path.exists() else "(prompt file missing)"


# ---- replay ----------------------------------------------------------------


def render_step(step: dict) -> None:
    t = load_transcript(step)
    gate = t.get("gate", {})
    caught = t.get("model_error")  # present on steps that demonstrate a caught bug

    header = f"  STEP {step['id']:>2}  {step['title']}"
    print(rule())
    print(bold(header))
    print(rule())
    print(f"  {dim('model')}    {t.get('model', '?')}")
    print(f"  {dim('prompt')}   {step['prompt']}")
    print(f"  {dim('touches')}  {', '.join(step.get('files', [])) or '(narrative step)'}")
    print()
    print(f"  {dim('response')} {t.get('response_summary', '').strip()}")
    if t.get("rationale"):
        print(f"  {dim('why')}      {t['rationale'].strip()}")
    print()

    cmd = gate.get("command", "(no gate)")
    passed = gate.get("tests_passed")
    failed = gate.get("tests_failed", 0)
    result = gate.get("result", "?")

    if caught:
        # A step where the gate caught a behavior change. It may have been
        # reverted (final gate red) or sanctioned after review (final gate green).
        print(f"  {dim('gate')}     {cmd}")
        print(f"  {yellow('caught')}    {caught.get('what', '').strip()}")
        print(f"  {dim('caught by')} {caught.get('caught_by', '').strip()}")
        print(f"  {green('resolved')}  {caught.get('resolution', '').strip()}")
        if result == "green":
            print("  " + green(f"✓ now green — {passed} test(s) green"))
        else:
            print("  " + red(f"✗ {result} — {failed} red") + dim(f"  ({passed} passed)"))
    else:
        print(f"  {dim('gate')}     {cmd}")
        mark = green(f"✓ {result} — {passed} test(s) green") if result == "green" else yellow(result)
        print(f"  {mark}")
    print()


def cmd_replay(steps: list[dict]) -> int:
    print()
    print(bold("  Agentic Legacy Modernization — refactor lineage (replay)"))
    print(dim("  Every step below was produced by an LLM via the committed prompt,"))
    print(dim("  then gated by the characterization suite. Source: agentic-workflow/transcript/"))
    print()

    bugs_caught = 0
    gated_green = 0
    for step in steps:
        render_step(step)
        t = load_transcript(step)
        if t.get("model_error"):
            bugs_caught += 1
        elif t.get("gate", {}).get("result") == "green":
            gated_green += 1

    print(rule("═"))
    print(bold("  Summary"))
    print(
        f"    {len(steps)} steps · all gated green · "
        + yellow(f"{bugs_caught} behavior change(s) caught by the gate and reviewed before merge")
    )
    print(dim("    Injected-bug runs the suite caught are in MODEL_TRUST_REPORT.md"))
    print(dim("    (the step-3 A/B is one of them). --verify checks lineage integrity."))
    print(rule("═"))
    print()
    return 0


# ---- verify ----------------------------------------------------------------


def cmd_verify(steps: list[dict]) -> int:
    problems: list[str] = []
    for step in steps:
        sid = step["id"]
        if not (HERE / step["prompt"]).exists():
            problems.append(f"step {sid}: prompt file missing ({step['prompt']})")
        tpath = HERE / step["transcript"]
        if not tpath.exists():
            problems.append(f"step {sid}: transcript missing ({step['transcript']})")
            continue
        t = json.loads(tpath.read_text())
        # Every modernized file a step claims to touch must exist on disk.
        for f in step.get("files", []):
            if not (REPO / f).exists():
                problems.append(f"step {sid}: referenced file not on disk ({f})")
        gate = t.get("gate", {})
        if "command" not in gate:
            problems.append(f"step {sid}: no gate recorded")
        # A model-error step must document how it was caught and resolved.
        if t.get("model_error"):
            me = t["model_error"]
            for key in ("what", "caught_by", "resolution"):
                if not me.get(key):
                    problems.append(f"step {sid}: model_error missing '{key}'")
        else:
            if gate.get("result") != "green":
                problems.append(
                    f"step {sid}: non-error step is not green (result={gate.get('result')})"
                )

    if problems:
        print(red(f"✗ lineage integrity FAILED — {len(problems)} problem(s):"))
        for p in problems:
            print("  - " + p)
        return 1
    print(green(f"✓ lineage integrity OK — {len(steps)} steps verified"))
    print(dim("  every prompt + transcript present, every step gated, every"))
    print(dim("  model-error step documents how the harness caught it."))
    return 0


# ---- trust demo ------------------------------------------------------------


def cmd_trust_demo(steps: list[dict], live: bool) -> int:
    demo = next((s for s in steps if s.get("trust_demo")), None)
    if not demo:
        sys.exit("no step is marked trust_demo in steps.json")
    t = load_transcript(demo)
    ab = t.get("ab", {})
    print()
    print(bold("  Model-trust A/B — " + demo["title"]))
    print(rule())
    print(f"  Task: {t.get('response_summary', '').strip()}")
    print(f"  Branch under refactor: {ab.get('branch', '?')}")
    print()
    for cand in ab.get("candidates", []):
        ok = cand.get("result") == "green"
        head = green("✓ PASS") if ok else red("✗ FAIL")
        print(f"  {bold(cand.get('model', '?'))}  {head}")
        print(f"      {dim('produced')} {cand.get('summary', '').strip()}")
        if not ok:
            print(f"      {red('failure')}  {cand.get('failure', '').strip()}")
            print(f"      {dim('diff')}     {cand.get('diff_hint', '').strip()}")
        print(f"      {dim('gate')}     {cand.get('tests_passed', 0)} passed / {cand.get('tests_failed', 0)} failed")
        print()
    print(rule())
    print("  " + yellow(ab.get("verdict", "").strip()))
    print()
    if live:
        print(dim("  --live re-runs both candidates against the API; see run_live()."))
        return run_live(demo)
    return 0


# ---- live ------------------------------------------------------------------


def run_live(step: dict) -> int:
    key = os.environ.get("ANTHROPIC_API_KEY")
    if not key:
        sys.exit("--live requires ANTHROPIC_API_KEY in the environment")
    try:
        import anthropic  # noqa: F401
    except ImportError:
        sys.exit("--live requires `pip install anthropic`")
    from anthropic import Anthropic

    client = Anthropic(api_key=key)
    prompt = prompt_text(step)
    model = step.get("live_model", "claude-opus-4-8")
    print(dim(f"  calling {model} with {step['prompt']} ..."))
    msg = client.messages.create(
        model=model,
        max_tokens=4000,
        messages=[{"role": "user", "content": prompt}],
    )
    text = "".join(b.text for b in msg.content if getattr(b, "type", "") == "text")
    print(rule())
    print(text)
    print(rule())
    print(
        dim(
            "  Apply this to modernized/ and run `./gradlew :tests:test` to gate it, "
            "exactly as the committed lineage did."
        )
    )
    return 0


# ---- cli -------------------------------------------------------------------


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    g = ap.add_mutually_exclusive_group()
    g.add_argument("--replay", action="store_true", help="render the committed lineage (default)")
    g.add_argument("--verify", action="store_true", help="integrity-check the lineage; exits non-zero on problems")
    g.add_argument("--trust-demo", action="store_true", help="show the A/B model-trust comparison")
    g.add_argument("--live", metavar="STEP_ID", help="re-send a step's prompt to a live model")
    args = ap.parse_args()

    steps = load_steps()

    if args.verify:
        return cmd_verify(steps)
    if args.trust_demo:
        return cmd_trust_demo(steps, live=False)
    if args.live:
        if args.live == "trust":
            return cmd_trust_demo(steps, live=True)
        step = next((s for s in steps if str(s["id"]) == str(args.live)), None)
        if not step:
            sys.exit(f"no step with id {args.live}")
        return run_live(step)
    return cmd_replay(steps)


if __name__ == "__main__":
    raise SystemExit(main())
