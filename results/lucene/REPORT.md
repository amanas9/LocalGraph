# Lucene cross-module benchmark

| Mode | Total tokens | Savings vs search | Median | Range | Cached input | Uncached input | Output | Median seconds | Exact tasks | Correct / returned | Expected |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| baseline | 337,146 | — | 112,348 | 106,406–118,392 | 296,999 | 35,988 | 4,159 | 48.27 | 11/15 | 131/133 | 135 |
| classic | 170,113 | 49.5% | 60,118 | 49,649–60,346 | 155,271 | 12,553 | 2,289 | 26.74 | 15/15 | 135/135 | 135 |
| batch | 139,971 | 58.5% | 46,633 | 46,625–46,713 | 127,934 | 10,066 | 1,971 | 24.26 | 15/15 | 135/135 | 135 |

## Paired rounds

| Round | Classic vs search | Batch vs search | Batch vs classic |
|---|---:|---:|---:|
| 1 | 46.5% | 58.5% | 22.4% |
| 2 | 58.1% | 60.6% | 6.1% |
| 3 | 43.3% | 56.1% | 22.6% |
| Overall | 49.5% | 58.5% | 17.7% |

Positive percentages mean fewer total tokens. Each session includes all five questions. Cached tokens are included in input, reasoning in output. Total is input plus output.

## Exact matches per question

| Mode | A · phrase | B · indexing | C · semantic search | D · facet term | E · span query |
|---|---:|---:|---:|---:|---:|
| baseline | 3/3 | 0/3 | 2/3 | 3/3 | 3/3 |
| classic | 3/3 | 3/3 | 3/3 | 3/3 | 3/3 |
| batch | 3/3 | 3/3 | 3/3 | 3/3 | 3/3 |

## Sessions

| Trial | Input | Cached | Output | Total | Outer calls | Shell | MCP | Text estimate | Seconds | Exact | Correct / returned |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| [baseline1](baseline1.json) | 110,968 | 99,974 | 1,380 | 112,348 | 6 | 6 | 0 | 7,248 | 48.87 | 3/5 | 43/45 |
| [baseline2](baseline2.json) | 116,959 | 105,378 | 1,433 | 118,392 | 6 | 6 | 0 | 7,735 | 48.27 | 4/5 | 44/44 |
| [baseline3](baseline3.json) | 105,060 | 91,647 | 1,346 | 106,406 | 5 | 5 | 0 | 9,778 | 42.38 | 4/5 | 44/44 |
| [classic1](classic1.json) | 59,348 | 55,316 | 770 | 60,118 | 4 | 0 | 5 | 1,180 | 26.74 | 5/5 | 45/45 |
| [classic2](classic2.json) | 48,909 | 44,556 | 740 | 49,649 | 3 | 0 | 5 | 1,180 | 25.67 | 5/5 | 45/45 |
| [classic3](classic3.json) | 59,567 | 55,399 | 779 | 60,346 | 4 | 0 | 5 | 1,180 | 28.06 | 5/5 | 45/45 |
| [batch1](batch1.json) | 45,987 | 42,636 | 646 | 46,633 | 3 | 0 | 1 | 347 | 24.26 | 5/5 | 45/45 |
| [batch2](batch2.json) | 46,011 | 42,652 | 614 | 46,625 | 3 | 0 | 1 | 347 | 22.75 | 5/5 | 45/45 |
| [batch3](batch3.json) | 46,002 | 42,646 | 711 | 46,713 | 3 | 0 | 1 | 347 | 25.51 | 5/5 | 45/45 |

Outer calls may wrap several commands or MCP operations. Text estimates use CL100K_BASE on visible shell output and MCP text only. Timings include CLI startup and exclude source preparation and indexing. See the [protocol](../../LUCENE.md), [prompt](prompt.txt), [javac answer key](expected.json) and [index statistics](index.json).
