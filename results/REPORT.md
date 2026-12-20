# LocalGraph benchmark

Fixture `5e64882444e1bb1c69473c65fb248a9774c5198d` with jtokkit 1.1.0 CL100K_BASE. Positive savings mean fewer graph tokens.

| Tool outputs | Git | SCIP + Neo4j MCP | Savings |
|---|---:|---:|---:|
| Find direct callers of Service.validate | 48 | 24 | +50.0% |
| Trace Batch.run downstream to Audit.log | 53 | 50 | +5.7% |
| Find all upstream callers of Store.save | 96 | 50 | +47.9% |
| Trace RefundApi.submit to its terminal method | 36 | 33 | +8.3% |
| Rename Store.save to persist including callers, keep Ledger.save, compile and test | 223 | 205 | +8.1% |
| One suite after discovery | 456 | 362 | +20.6% |
| First suite including discovery | 456 | 900 | -97.4% |
| Four suites sharing discovery | 1824 | 1986 | -8.9% |

| Arm | Passed | Calls per suite | First suite ms | Warm median ms | Warm range ms |
|---|---|---|---|---|---|
| baseline | 20/20 | 18 | 490 | 496 | 477–645 |
| graph | 20/20 | 8 | 423 | 378 | 367–384 |

All four suites produced identical token counts within each arm. MCP initialization and tool listing added 538 tokens and two calls once. The first cumulative reduction occurs at suite 6 if discovery is shared. Times sum task durations including edits and tests. First means first measured in process, with no cache flush. Setup, indexing and discovery are separate. See [method and limitations](../README.md).
