# Single-service benchmark

The [Visits runner](../../tests/ServiceTrials.java) extracts only Visit, VisitRepository and VisitResource from the public PetClinic commit 68549f192d730d9967c6fcde58cdcbb1ffb07e8c. It asks which endpoints call findByPetIdIn, findByPetId and setPetId and checks the declaration lines in order. The answer is 73, 68 and 58. No other service contributes graph edges.

## End-to-end Codex usage

Two fresh, ephemeral runs per approach with gpt-6.3-astra at low effort. Order reversed in the second round. Means include cached input once plus output. Uncached input excludes provider cache hits. The range shows the two totals. Time includes agent startup and any prefetch subprocess. Source staging and the initial index build are separate.

| Approach | Mean total | Range | Saved | Uncached input | Seconds | Exact | MCP calls | Shell commands |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| source | 22,839 | 22,419–23,259 | +0.0% | 7,490 | 8.91 | 2/2 | 0 | 2 |
| mcp | 33,520 | 33,516–33,524 | -46.8% | 2,635 | 12.42 | 2/2 | 2 | 0 |
| prefetch | 11,059 | 11,059–11,059 | +51.6% | 2,344 | 5.28 | 2/2 | 0 | 0 |

Source search completed in one shell command per session. Required MCP used one successful batched call each time and incurred tool discovery overhead. Prefetch passed the same three English questions to the local CLI and supplied the returned evidence in the initial prompt. The benchmark separates questions from the required output format and asks for short line numbers. Treat these results as evidence for this task only. They do not measure monetary savings or an entire development session.

## Scale and refresh

The [scale runner](../../tests/ServiceScale.java) uses a separate, larger Java corpus for latency and equivalence checks. It copies the pinned Spring Framework selection into a temporary directory. This is a compiler stress test, not a deployed application.

| Measurement | Result |
|---|---:|
| Files | 2,934 |
| Methods | 25,371 |
| Initial index | 7.20 s |
| Fresh Java process using snapshot, median of 3 | 399.6 ms |
| Resident query including change scan, median of 7 | 28.4 ms |
| In-memory traversal only, median of 7 | 0.155 ms |
| Single body edit, one observation | 300.4 ms |
| Files recompiled | 1 |
| Definitions, callers and references equal to clean rebuild | true |

The scale edit adds one comment in a method, shifting reference lines. [ServiceCheck](../../tests/ServiceCheck.java) separately changes an actual call, exercises overloads, test impact, deleted and added files, cache isolation, compile failures, preserved timestamps and concurrent Java processes. Measurements use the default metadata scan. Strict content hashing costs extra.

## Reproduction

Use make service-test for local regression checks and make service-scale for the local scale run. Both require the previously prepared Spring dependency directory. The scale run also requires the unchanged pinned Spring public checkout. Use make service-trials only for the six hosted Codex runs with the public PetClinic checkout. Regenerate this report with make service-report. Replays replace the corresponding result files. The [setup guide](../../SERVICE.md) covers the packaged runtime.
