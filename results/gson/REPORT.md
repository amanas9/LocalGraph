# Gson 2.10.1 · measured Codex usage

| Trial | Input | Cached input | Output | Total | Seconds | Tool calls | Shell commands | MCP calls | Correct |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| [baseline1](baseline1.json) | 51779 | 46274 | 366 | 52145 | 18.025 | 3 | 3 | 0 | 5/5 |
| [baseline2](baseline2.json) | 79980 | 74379 | 538 | 80518 | 24.843 | 5 | 5 | 0 | 5/5 |
| [baseline3](baseline3.json) | 52577 | 46569 | 446 | 53023 | 21.259 | 3 | 4 | 0 | 5/5 |
| [graph1](graph1.json) | 72932 | 68496 | 443 | 73375 | 23.544 | 5 | 2 | 4 | 5/5 |
| [graph2](graph2.json) | 60424 | 52373 | 433 | 60857 | 21.223 | 4 | 2 | 6 | 5/5 |
| [graph3](graph3.json) | 73943 | 68465 | 520 | 74463 | 25.173 | 5 | 3 | 6 | 5/5 |

**baseline** had a median of 53,023 tokens (52,145–80,518), 5,601 uncached input tokens and 21.259 s elapsed (18.025–24.843 s). Total over three runs was 185,686.

**graph** had a median of 73,375 tokens (60,857–74,463), 5,478 uncached input tokens and 23.544 s elapsed (21.223–25.173 s). Total over three runs was 208,695.

Graph token change was +38.4% by median and +12.4% summed across trials.

Cached input is included in input. Total equals input plus output. CLI tool calls can wrap multiple shell commands or MCP operations. These event columns overlap. See [protocol and limitations](../../GSON.md).
