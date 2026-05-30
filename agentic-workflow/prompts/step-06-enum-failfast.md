# Step 6 — Convention enum + fail fast

Replace the legacy dual-typed dispatch (a String at one entry point, an int field
at another, with a silent fallback to a buggy default branch) with a
`DayCountConvention` enum binding each convention to its strategy.

- `fromCode(String)` and `fromLegacyCode(int)` resolve inputs strictly and throw
  `UnknownConventionException` on anything unrecognized — **no silent fallback**.
- Keep `legacyCode()` so the engine can still read the integer codes persisted in
  the legacy trade DB.

This deletes the legacy default branch entirely (and with it the latent
missing-guard 30/360 clone that lived there).

Gate: characterization stays green; add a unit test that an unknown convention
throws rather than guessing.
