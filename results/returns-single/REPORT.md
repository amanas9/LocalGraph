# One Codex agent on Spoke returns

One agent retrieved and cited the original inventory decisions in all three memory runs. All nine patches passed all tests on the first attempt. This ticket gave the agent all five relevant Java files up front, including 53 visible checks. Historical context cost extra tokens without a measurable improvement in the resulting code.

[Inspect all nine patches and timings](benchmark.html) · [Evidence and citations](evidence.json) · [Trial measurements](trials.csv) · [Replay instructions](../../tests/returns/README.md)

| Single-agent context | Median tokens | Median wall | With setup | Wall range | Passed |
|---|---:|---:|---:|---:|---:|
| Source files | 13,872 | 14.78 s | 14.78 s | 14.20–16.36 s | 3/3 |
| Source and code graph | 13,956 | 14.01 s | 14.19 s | 13.75–17.08 s | 3/3 |
| Source, code graph and stock history | 14,846 | 15.99 s | 16.23 s | 15.26–16.45 s | 3/3 |

The three configurations ran in rotating order on isolated copies with gpt-6.3-astra at low effort. The harness compared the actual JSON packets after removing graph and history fields. All remaining data matched. The two graph configurations received identical impact results. The history configuration alone received five verified handoffs via StoreApp.update → Inventory.adjust and explicitly cited [T1:implement] in all three summaries. The prompt requested citations when useful. This demonstrates successful retrieval and attribution, not causation.

Total usage for these nine runs was 127,659 tokens with zero cached input reported. The graph plus history cost 974 more tokens than source alone and 890 more than the graph alone by difference of medians. Timings include lookup, generation, applying edits and running visible tests. Setup includes initial indexing and scratch board preparation. The three timing ranges overlap.

Every patch passed 53 visible and nine withheld checks. Each matched the same 10,000 independently generated cases, including 3,577 valid and 6,423 invalid requests. Every patch added 20 lines and replaced one line in StoreApp.update. Each kept immutable stock adjustment, used a long balance and scanned intervening events. All raised maximum control nesting from four to six. Extracting a return eligibility helper remains a reasonable maintainability improvement.

The [earlier five-role run](../returns/REPORT.md) with memory used a median 81,784 tokens and 45.52 seconds. One agent with memory used 81.8% fewer tokens and took 64.9% less time by comparison. The earlier runs were separate and included independent verification and review. The single-agent harness supplied context and graded patches without simulating five ticket completions. This test does not measure the value of independent review on complex changes or replacing source files with graph excerpts.
