# Spring navigation and resumption

Two rounds per project using gpt-6.3-astra at low reasoning effort. Each row shows arithmetic means per question. Total includes cached input once and output. Fresh input excludes cached tokens. Savings use the first row of each table as baseline. MCP counts sessions with an MCP call. Exact requires all requested arrays to match. See [protocol](../../SPRING.md) and [raw results](runs/).

## Both projects

### First question

| Mode | Total tokens | Saved | Fresh input | Output | Seconds | MCP | Exact |
|---|---:|---:|---:|---:|---:|---:|---:|
| search | 42,039 | +0.0% | 4,109 | 249 | 15.47 | 0/4 | 4/4 |
| classic | 48,341 | -15.0% | 4,335 | 287 | 16.00 | 0/4 | 4/4 |
| batch | 42,910 | -2.1% | 4,535 | 268 | 16.16 | 0/4 | 4/4 |
| directClassic | 48,789 | -16.1% | 3,247 | 197 | 14.15 | 4/4 | 4/4 |
| directBatch | 42,414 | -0.9% | 2,751 | 187 | 13.22 | 4/4 | 4/4 |
| directSnapshot | 33,760 | +19.7% | 2,658 | 143 | 11.91 | 4/4 | 4/4 |
| prefetch | 11,150 | +73.5% | 2,378 | 69 | 6.43 | 0/4 | 4/4 |

### Follow-up with additional rename analysis

| Mode | Total tokens | Saved | Fresh input | Output | Seconds | MCP | Exact |
|---|---:|---:|---:|---:|---:|---:|---:|
| fresh | 43,872 | +0.0% | 5,019 | 265 | 15.44 | 0/4 | 4/4 |
| freshBatch | 41,873 | +4.6% | 4,037 | 234 | 14.60 | 1/4 | 4/4 |
| resume | 16,295 | +62.9% | 264 | 68 | 6.70 | 0/4 | 4/4 |
| resumeBatch | 16,797 | +61.7% | 262 | 67 | 6.88 | 0/4 | 4/4 |
| memory | 29,085 | +33.7% | 3,336 | 182 | 11.60 | 0/4 | 4/4 |
| markdown | 50,098 | -14.2% | 3,998 | 285 | 17.24 | 0/4 | 4/4 |
| hybrid | 26,210 | +40.3% | 3,286 | 154 | 10.80 | 0/4 | 4/4 |
| prefetchFollow | 14,113 | +67.8% | 2,556 | 85 | 7.24 | 0/4 | 4/4 |

## spring

### First question

| Mode | Total tokens | Saved | Fresh input | Output | Seconds | MCP | Exact |
|---|---:|---:|---:|---:|---:|---:|---:|
| search | 36,733 | +0.0% | 4,350 | 244 | 13.77 | 0/2 | 2/2 |
| classic | 43,045 | -17.2% | 4,621 | 291 | 14.59 | 0/2 | 2/2 |
| batch | 38,046 | -3.6% | 5,142 | 254 | 14.67 | 0/2 | 2/2 |
| directClassic | 51,881 | -41.2% | 3,361 | 240 | 15.43 | 2/2 | 2/2 |
| directBatch | 45,371 | -23.5% | 2,817 | 232 | 14.56 | 2/2 | 2/2 |
| directSnapshot | 33,829 | +7.9% | 2,695 | 171 | 12.88 | 2/2 | 2/2 |
| prefetch | 11,185 | +69.6% | 2,414 | 67 | 5.89 | 0/2 | 2/2 |

### Follow-up with additional rename analysis

| Mode | Total tokens | Saved | Fresh input | Output | Seconds | MCP | Exact |
|---|---:|---:|---:|---:|---:|---:|---:|
| fresh | 39,202 | +0.0% | 5,664 | 255 | 13.86 | 0/2 | 2/2 |
| freshBatch | 37,444 | +4.5% | 4,782 | 255 | 14.71 | 0/2 | 2/2 |
| resume | 13,363 | +65.9% | 245 | 73 | 6.34 | 0/2 | 2/2 |
| resumeBatch | 14,155 | +63.9% | 245 | 73 | 6.19 | 0/2 | 2/2 |
| memory | 23,391 | +40.3% | 3,378 | 184 | 9.99 | 0/2 | 2/2 |
| markdown | 41,446 | -5.7% | 4,210 | 257 | 15.64 | 0/2 | 2/2 |
| hybrid | 23,470 | +40.1% | 3,456 | 175 | 10.61 | 0/2 | 2/2 |
| prefetchFollow | 11,240 | +71.3% | 2,463 | 73 | 6.28 | 0/2 | 2/2 |

## clinic

### First question

| Mode | Total tokens | Saved | Fresh input | Output | Seconds | MCP | Exact |
|---|---:|---:|---:|---:|---:|---:|---:|
| search | 47,346 | +0.0% | 3,868 | 254 | 17.17 | 0/2 | 2/2 |
| classic | 53,638 | -13.3% | 4,049 | 282 | 17.40 | 0/2 | 2/2 |
| batch | 47,775 | -0.9% | 3,928 | 283 | 17.65 | 0/2 | 2/2 |
| directClassic | 45,696 | +3.5% | 3,133 | 154 | 12.86 | 2/2 | 2/2 |
| directBatch | 39,457 | +16.7% | 2,684 | 143 | 11.89 | 2/2 | 2/2 |
| directSnapshot | 33,692 | +28.8% | 2,622 | 116 | 10.93 | 2/2 | 2/2 |
| prefetch | 11,116 | +76.5% | 2,341 | 71 | 6.98 | 0/2 | 2/2 |

### Follow-up with additional rename analysis

| Mode | Total tokens | Saved | Fresh input | Output | Seconds | MCP | Exact |
|---|---:|---:|---:|---:|---:|---:|---:|
| fresh | 48,541 | +0.0% | 4,375 | 276 | 17.01 | 0/2 | 2/2 |
| freshBatch | 46,301 | +4.6% | 3,293 | 213 | 14.49 | 1/2 | 2/2 |
| resume | 19,227 | +60.4% | 283 | 64 | 7.05 | 0/2 | 2/2 |
| resumeBatch | 19,440 | +60.0% | 279 | 60 | 7.57 | 0/2 | 2/2 |
| memory | 34,779 | +28.4% | 3,294 | 180 | 13.22 | 0/2 | 2/2 |
| markdown | 58,751 | -21.0% | 3,787 | 314 | 18.85 | 0/2 | 2/2 |
| hybrid | 28,950 | +40.4% | 3,117 | 132 | 11.00 | 0/2 | 2/2 |
| prefetchFollow | 16,987 | +65.0% | 2,649 | 96 | 8.19 | 0/2 | 2/2 |

## Incorrect runs

None.

## Combined cost of both questions

Mean of four paired sessions per strategy. Follow-up comparisons above exclude the first question.

| First + follow-up | Total tokens | Fresh input | Seconds |
|---|---:|---:|---:|
| search + fresh | 85,911 | 9,128 | 30.91 |
| search + resume | 58,334 | 4,373 | 22.17 |
| search + memory | 71,124 | 7,445 | 27.07 |
| search + markdown | 92,138 | 8,107 | 32.72 |
| batch + resumeBatch | 59,707 | 4,797 | 23.04 |
| prefetch + prefetchFollow | 25,263 | 4,933 | 13.67 |

## Local retrieval latency

Medians in milliseconds across five runs. Miss starts a new JVM with an empty answer cache. Resume reloads the last request in a fresh process. Extend adds the third query. Same JVM repeats the three queries in an open process.

| Project | Backend | Miss | Restart | Resume | Extend | Same JVM |
|---|---|---:|---:|---:|---:|---:|
| spring | Neo4j + cache | 713.169 | 83.29 | 70.876 | 709.714 | 0.31 |
| spring | Snapshot | 63.462 | 63.782 | 63.424 | 64.505 | 0.375 |
| clinic | Neo4j + cache | 695.479 | 96.075 | 70.267 | 677.349 | 0.2 |
| clinic | Snapshot | 65.682 | 63.675 | 63.818 | 66.787 | 0.173 |
