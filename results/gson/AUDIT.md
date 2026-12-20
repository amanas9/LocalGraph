# Gson token audit

| Trial | Cached input | Uncached input | Output | Total | Outer tool calls | Shell output estimate | MCP text estimate | Combined text estimate |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| baseline1 | 46274 | 5505 | 366 | 52145 | 3 | 2349 | 0 | 2349 |
| baseline2 | 74379 | 5601 | 538 | 80518 | 5 | 2189 | 0 | 2189 |
| baseline3 | 46569 | 6008 | 446 | 53023 | 3 | 2876 | 0 | 2876 |
| baseline | 167222 | 17114 | 1350 | 185686 | 11 | 7414 | 0 | 7414 |
| graph1 | 68496 | 4436 | 443 | 73375 | 5 | 579 | 344 | 923 |
| graph2 | 52373 | 8051 | 433 | 60857 | 4 | 572 | 340 | 912 |
| graph3 | 68465 | 5478 | 520 | 74463 | 5 | 1460 | 340 | 1800 |
| graph | 189334 | 17965 | 1396 | 208695 | 14 | 2611 | 1024 | 3635 |
| Graph minus baseline | 22112 | 851 | 46 | 23009 | 3 | -4803 | 1024 | -3779 |

The first four numbers per row come from Codex usage. Cached input is counted once. Outer calls count completed tool_call events, which may group several operations. The last three columns use CL100K_BASE on individual shell aggregated_output and MCP content text fields only. They exclude prompts, schemas, wrappers and file_change events. They cannot be added to or subtracted from provider usage.

Offline projection for the four navigation questions in prompt order. Four full graph text results cost 344 estimated tokens. One array of sorted declaration lines costs 44 and matches all four keys. This omits file identity and is specific to this prompt. No model usage savings were measured for this projection.
