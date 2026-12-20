# PetClinic Customers · complete code changes

Eighteen separate Codex sessions, three tasks and two rounds per mode. Every run starts from the same Git tree. See [protocol](../../EDIT-BENCHMARK.md) for task definitions, limits and replay steps. All scored attempts count, including failures.

## End-to-end results

Means per task. Saved compares the mean total against source search. Total counts cached input once. A larger count of cached tokens can outweigh a reduction in new input. No prices or billing assumptions are applied.

| Mode | Mean total | Saved | Fresh input | Cached input | Output | Seconds | Agent calls | Passed |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| source | 62,777 | +0.0% | 4,461 | 57,723 | 594 | 29.21 | 4.00 | 6/6 |
| current | 76,990 | -22.6% | 4,777 | 71,565 | 648 | 29.21 | 5.17 | 6/6 |
| slices | 61,682 | +1.7% | 4,628 | 56,449 | 605 | 25.89 | 4.00 | 6/6 |

## Paired comparison

Savings are computed for each matching task and round, then summarized by the median. Positive percentages favor MCP. Wins count lower total tokens.

| Mode | Median total | Min–max | Median saved | Fresh input saved | Calls saved | Time saved | Wins |
|---|---:|---:|---:|---:|---:|---:|---:|
| source | 62,059 | 61,510–64,706 | +0.0% | +0.0% | +0.0% | +0.0% | — |
| current | 75,118 | 73,643–87,174 | -21.7% | -4.2% | -25.0% | -15.7% | 0/6 |
| slices | 61,517 | 61,058–62,569 | +0.8% | +1.6% | +0.0% | -3.7% | 4/6 |

## Latency and cache sensitivity

Seconds per trial. The last column adds initial indexing to the observed agent wall time. It excludes fixture creation and the evaluator. Provider caching was uncontrolled.

| Mode | Cached share of input | Median seconds | Min–max seconds | Mean including index |
|---|---:|---:|---:|---:|
| source | 92.8% | 24.50 | 23.04–51.15 | 29.21 |
| current | 93.7% | 29.65 | 25.81–31.26 | 29.77 |
| slices | 92.4% | 25.09 | 23.65–29.97 | 26.42 |

## Task breakdown

Two-run means.

| Change | Source | Current MCP | Saved | Excerpt MCP | Saved |
|---|---:|---:|---:|---:|---:|
| type | 61,574 | 74,323 | -20.7% | 61,080 | +0.8% |
| chip | 62,059 | 76,239 | -22.8% | 62,458 | -0.6% |
| name | 64,699 | 80,409 | -24.3% | 61,507 | +4.9% |

## Tool audit

Totals over six runs, except median indexing time. Read commands include file searches and listings. The last two columns are CL100K estimates of returned text only. They exclude tool discovery and framing and are separate from measured Codex usage.

| Mode | Median index ms | MCP successes / attempts | Shell commands | Reads | Reads after MCP | Tool errors | Shell text | Graph text |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| source | 0 | 0 / 0 | 18 | 12 | 0 | 0 | 9,093 | 0 |
| current | 549 | 6 / 6 | 16 | 11 | 11 | 0 | 6,159 | 2,844 |
| slices | 529 | 6 / 6 | 12 | 6 | 6 | 0 | 4,621 | 11,138 |

The excerpt tool returned 826 distinct non-path lines of at least 20 characters summed across runs. Later shell output repeated 164 (19.9%) verbatim after trimming. This misses reformatted and numbered lines. It measures overlap, not token attribution.

## Proposed acceptance thresholds

| Mode | ≥30% paired token savings | ≥40% fresh input savings | ≥30% call savings | No median paired slowdown | At least baseline accuracy |
|---|---|---|---|---|---|
| current | Miss | Miss | Miss | Miss | Pass |
| slices | Miss | Miss | Miss | Miss | Pass |

## Individual runs

| Run | Total | Fresh input | Seconds | Agent calls | Smoke + acceptance | Audit | Diff |
|---|---:|---:|---:|---:|---|---|---|
| [type-1-source](type-1-source.json) | 61,510 | 4,405 | 23.40 | 4 | Pass | [Checks](checks/type-1-source.json) | [Patch](patches/type-1-source.patch) |
| [type-1-current](type-1-current.json) | 74,003 | 4,563 | 28.60 | 5 | Pass | [Checks](checks/type-1-current.json) | [Patch](patches/type-1-current.patch) |
| [type-1-slices](type-1-slices.json) | 61,102 | 4,429 | 24.16 | 4 | Pass | [Checks](checks/type-1-slices.json) | [Patch](patches/type-1-slices.patch) |
| [type-2-source](type-2-source.json) | 61,637 | 4,439 | 23.04 | 4 | Pass | [Checks](checks/type-2-source.json) | [Patch](patches/type-2-source.patch) |
| [type-2-current](type-2-current.json) | 74,642 | 4,768 | 25.81 | 5 | Pass | [Checks](checks/type-2-current.json) | [Patch](patches/type-2-current.patch) |
| [type-2-slices](type-2-slices.json) | 61,058 | 4,269 | 24.00 | 4 | Pass | [Checks](checks/type-2-slices.json) | [Patch](patches/type-2-slices.patch) |
| [chip-1-source](chip-1-source.json) | 61,821 | 4,713 | 28.69 | 4 | Pass | [Checks](checks/chip-1-source.json) | [Patch](patches/chip-1-source.patch) |
| [chip-1-current](chip-1-current.json) | 75,593 | 4,937 | 30.12 | 5 | Pass | [Checks](checks/chip-1-current.json) | [Patch](patches/chip-1-current.patch) |
| [chip-1-slices](chip-1-slices.json) | 62,569 | 5,122 | 29.97 | 4 | Pass | [Checks](checks/chip-1-slices.json) | [Patch](patches/chip-1-slices.patch) |
| [chip-2-source](chip-2-source.json) | 62,297 | 2,386 | 51.15 | 4 | Pass | [Checks](checks/chip-2-source.json) | [Patch](patches/chip-2-source.patch) |
| [chip-2-current](chip-2-current.json) | 76,885 | 5,346 | 31.26 | 5 | Pass | [Checks](checks/chip-2-current.json) | [Patch](patches/chip-2-current.patch) |
| [chip-2-slices](chip-2-slices.json) | 62,347 | 4,997 | 27.52 | 4 | Pass | [Checks](checks/chip-2-slices.json) | [Patch](patches/chip-2-slices.patch) |
| [name-1-source](name-1-source.json) | 64,692 | 5,415 | 24.56 | 4 | Pass | [Checks](checks/name-1-source.json) | [Patch](patches/name-1-source.patch) |
| [name-1-current](name-1-current.json) | 73,643 | 4,418 | 30.27 | 5 | Pass | [Checks](checks/name-1-current.json) | [Patch](patches/name-1-current.patch) |
| [name-1-slices](name-1-slices.json) | 61,931 | 4,631 | 26.03 | 4 | Pass | [Checks](checks/name-1-slices.json) | [Patch](patches/name-1-slices.patch) |
| [name-2-source](name-2-source.json) | 64,706 | 5,405 | 24.44 | 4 | Pass | [Checks](checks/name-2-source.json) | [Patch](patches/name-2-source.patch) |
| [name-2-current](name-2-current.json) | 87,174 | 4,629 | 29.18 | 6 | Pass | [Checks](checks/name-2-current.json) | [Patch](patches/name-2-current.patch) |
| [name-2-slices](name-2-slices.json) | 61,083 | 4,320 | 23.65 | 4 | Pass | [Checks](checks/name-2-slices.json) | [Patch](patches/name-2-slices.patch) |
