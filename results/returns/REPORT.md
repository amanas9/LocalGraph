# Spoke returns benchmark

**Use a single agent for this ticket.** In all three rounds it finished faster and used fewer tokens than either team. The patches passed the same tests and used essentially the same algorithm.

[Interactive report and all nine patches](benchmark.html) · [Trials](trials.csv) · [Per-role usage](roles.csv) · [Method and replay](../../tests/returns/README.md)

## Medians across three fresh starts per approach

| Approach | Total tokens | Wall time | Wall time including setup | Passing runs |
|---|---:|---:|---:|---:|
| One agent | 13,850 | 14.77 s | 14.77 s | 3/3 |
| Five roles without prior work | 77,358 | 44.18 s | 44.37 s | 3/3 |
| Five roles with stock-ticket memory | 81,784 | 45.52 s | 45.73 s | 3/3 |

The memory team used 5.9 times the tokens and 3.1 times the wall time of the solo agent by the ratio of medians. Most of the token difference came from the five sessions repeatedly consuming the source and task context. The memory team spent 4,426 more tokens at the median than the team with no previous ticket. Across the nine runs, 33 completed turns consumed 518,442 tokens including cached input once. No run required a repair.

Both teams used Neo4j for the active ticket and LocalGraph for code navigation. Only the memory team was seeded with the prior inventory ticket. Every one of its 15 role prompts contained five historical results. All 15 responses cited an earlier result when prompted to cite useful evidence. This establishes retrieval and references. It does not prove the answers depended on them. Memory was faster in one round and slower in two. The team's mean times were nearly identical, 45.83 seconds with prior context and 46.14 without.

## Code review

Every patch passed 53 visible checks and nine withheld cases, including SKU replacement, extreme quantities, malformed references and preventing rejected writes from changing the saved ledger. Each also matched the independent receipt model on the same 3,577 accepted and 6,423 rejected requests. There were no observed correctness differences.

All nine edits stayed in StoreApp.update. They resolve a sale by index, scan intervening events, subtract linked returns, check SKU lifetimes and reuse Inventory.adjust. All take linear time in the number of intervening events in the worst case. No variant introduced a new dependency or changed tests. Patches added 18–20 lines and replaced one line. The method grew from 39 to 56–58 lines, and maximum control nesting grew from four to six in all arms. Moving the eligibility calculation into a named helper would improve all three approaches. No variant had a clear maintainability advantage.

## How far the result travels

This was the original backend ticket with the sale-ID plumbing and tests already present. It excludes web UI work, payment handling and requirements discovery. Solo received the five files directly and ran one structured implementation turn with coordinator-run tests. Teams also received graph context, handoffs and separate verification and review. The team comparison isolates prior-ticket retrieval more closely than the solo comparison isolates the number of agents. Setup excludes Docker startup. Results reflect three trials of one well-specified change with uncontrolled provider latency. A single agent with Neo4j retrieval remains untested.
