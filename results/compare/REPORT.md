# Gson three-way comparison

| Approach | Total | Change vs search | Median | Range | Cached | Uncached | Output | Median s with tests | Passed |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| baseline | 144,017 | +0.0% | 48,087 | 47,279–48,651 | 129,834 | 13,119 | 1,064 | 18.94 | 15/15 |
| classic | 177,905 | +23.5% | 58,819 | 46,645–72,441 | 165,010 | 11,795 | 1,100 | 20.81 | 15/15 |
| batch | 147,869 | +2.7% | 45,377 | 45,369–57,123 | 138,492 | 8,606 | 771 | 15.53 | 15/15 |

Batch vs classic total token change was -16.9%.

| Session | Input | Cached | Uncached | Output | Total | Outer calls | Shell | MCP | Visible¹ | Agent s | With tests s | Passed |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| [baseline1](baseline1.json) | 46,952 | 42,486 | 4,466 | 327 | 47,279 | 3 | 2 | 0 | 1,730 | 16.79 | 17.81 | 5/5 |
| [baseline2](baseline2.json) | 48,293 | 44,040 | 4,253 | 358 | 48,651 | 3 | 3 | 0 | 1,489 | 19.56 | 20.78 | 5/5 |
| [baseline3](baseline3.json) | 47,708 | 43,308 | 4,400 | 379 | 48,087 | 3 | 3 | 0 | 1,466 | 17.90 | 18.94 | 5/5 |
| [classic1](classic1.json) | 46,366 | 42,716 | 3,650 | 279 | 46,645 | 3 | 0 | 5 | 408 | 16.61 | 17.68 | 5/5 |
| [classic2](classic2.json) | 71,967 | 67,572 | 4,395 | 474 | 72,441 | 5 | 2 | 5 | 865 | 24.87 | 26.07 | 5/5 |
| [classic3](classic3.json) | 58,472 | 54,722 | 3,750 | 347 | 58,819 | 4 | 1 | 5 | 480 | 19.79 | 20.81 | 5/5 |
| [batch1](batch1.json) | 45,147 | 42,330 | 2,817 | 230 | 45,377 | 3 | 0 | 1 | 59 | 14.39 | 15.53 | 5/5 |
| [batch2](batch2.json) | 56,810 | 53,836 | 2,974 | 313 | 57,123 | 4 | 1 | 1 | 112 | 19.68 | 20.73 | 5/5 |
| [batch3](batch3.json) | 45,141 | 42,326 | 2,815 | 228 | 45,369 | 3 | 0 | 1 | 59 | 14.25 | 15.30 | 5/5 |

Input includes cached tokens. Total equals input plus output. Each row covers one five-task session. Outer calls may group shell and MCP operations. Timings include CLI launch. The last time column adds Java edit, validation, compilation and smoke tests. Staging and the existing graph build are excluded.

¹ Visible text uses CL100K_BASE on shell output and MCP text only. This estimate is separate from provider usage. See [protocol](../../GSON.md) and [shared prompt](prompt.txt).
