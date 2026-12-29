# Returns benchmark protocol

The comparison starts at the saved Spoke returns ticket. This covers the Java ledger task. The original scaffold already includes request fields, sale IDs, conversion of legacy events and the return event field. Browser UI work and payment processing are outside the ticket. The same five Java files are provided to every implementation, including the original StockTest, StoreTest and ReturnTest. Only StoreApp.java may change.

## Experimental design

* Use JDK 21, Codex CLI 0.180.0-alpha.5.1, gpt-6.3-astra at low effort, ephemeral sessions and the service's exact-substring editing protocol. The build script pins the model in a private build copy. Model shell, web search, saved Codex memories, subagents and user config are disabled. The harness controls file writes and test execution.
* Solo gets the original objective, symbol, acceptance criteria, all five files and a request to self-review in one implementation call. It has no LocalGraph input or imposed extra review turn. The coordinator runs the visible tests after applying the answer. A failed test may trigger one repair using the test result.
* Both teams use the production Java coordinator, the indexed code graph, Neo4j task storage and same-ticket summaries. Impact and test planning can overlap. Implementation, verification and independent review follow. The orchestrator can reopen implementation once after failed verification or review. No sign-off is performed.
* The control team has a fresh board with no prior tickets. The memory team receives only the original stock ticket through Neo4j. T2 itself, earlier solutions and other trials are excluded. The same history citation instruction applies to every arm.
* Use one fresh checkout per trial. A snapshot equality check runs before timing. Run trials sequentially in three cyclic orders so each arm occupies each position once. Timed seconds include all CLI calls, service work during the run and visible tests. Setup seconds cover initial indexing, connection, ticket seeding and setup checks after staging. Neither time includes copying fixture files, hidden grading or package builds. Neo4j was already running. External latency and caching are uncontrolled.
* Count the input and output fields from every completed Codex turn. Cached input is a subset of input. Reasoning output is not added again. These are usage counts, not money. Require an accounted turn for each session. Service-role costs are split out in roles.csv.
* The baseline must fail the first valid return. The public suite has 53 checks. Independent grading recompiles each variant and repeats those checks plus nine withheld boundary checks. A fixed-seed model then constructs 100 histories with 100 return requests each using an independent receipt balance tracker. It checks correct rejection, per-sale balances, updated product metadata, event order, versioning and unchanged original records. Every candidate gets the same cases. This is regression evidence, not a proof of equivalence.
* Method length counts source lines, including the declaration and closing brace. Decision counts include if, switches, loops, conditional expressions and catch blocks. They exclude boolean subexpressions. Nesting is the deepest chain of these constructs. Inspect the diffs too. Neither metric is a standalone quality rating.

## Replay on this workspace

The live original run files under target/cycle-state and the sibling cycle-store project are required. Use a fresh benchmark output directory by moving any prior target/returns and results/returns directories aside first. The trial constructor refuses to reuse a trial directory. Keep the local Neo4j service running with its original .env file. No real store data is read. The full run consumes signed-in Codex usage, normally 33 sessions plus possible repairs.

From java-localgraph run

```sh
make service
sh tests/returns/build.sh
java -cp 'target/returns/classes:target/localgraph/lib/*' ReturnsBench stage
(cd target/returns/baseline && sh test.sh)
```

Confirm the baseline passes 17 and 16 checks and fails with Unknown action. Then run

```sh
java -cp 'target/returns/classes:target/localgraph/lib/*' ReturnsBench 1-solo 1-team 1-memory 2-team 2-memory 2-solo 3-memory 3-solo 3-team
sh tests/returns/collect.sh
```

The collector writes CSVs and patches under results/returns. Initial collection runs the hidden checks. If a candidate fails, retain the failure log and inspect the generated output before drawing conclusions. The harness runs the hosted trials' visible tests in Codex sandbox. Grade only trusted candidate changes locally. Rerunning the collector on existing logs requires no hosted calls. No production application or ticket is updated.

The report builder produces a standalone HTML page when all nine logs are available. The updated benchmark contains only a local default model override in the temporary build, leaving the deployed service unchanged. After collection you may compile Cleanup.java with the test classpath and run Cleanup to export the six disposable Neo4j boards under the trial directories and remove their nodes. This step needs local Neo4j connectivity. It verifies every trial's source scope, state location, version and stored ID before cleanup. Never point the benchmark at an application checkout as its trial directory.

## Follow-up experiment with a single implementation role

Use the same build and staged baseline above. This experiment writes to different trial directories so it can also run next to the completed team benchmark. Use new trial directories when repeating it. With Neo4j running, execute the following from java-localgraph. This consumes nine hosted Codex sessions if there are no repairs.

```sh
cpbench='target/returns/classes:target/localgraph/lib/*'
java -cp "$cpbench" ReturnsBench 1-plain 1-graph 1-recall 2-graph 2-recall 2-plain 3-recall 3-plain 3-graph
sh tests/returns/collect.sh single
```

The plain agent sees the five files, objective, symbol and acceptance criteria. The graph agent also receives the LocalGraph impact query. The recall agent receives the same impact query plus the five earlier stock handoffs retrieved by traversing the graph. Both graph variants use the same Neo4j infrastructure, with an empty prior history in the graph control. The runner requests the implementer's context without launching the planner, tester or reviewer. No fabricated role results are written. All approach prompts request self-review, use exact edits, and rely on the harness for visible tests. Costs include lookup for graph-enabled trials, and exclude initial setup unless stated otherwise. These are preloaded packets, so the agent does not have to discover or call MCP tools. The single-agent results measure the cost of adding information to the same complete files. They do not measure replacing full files with smaller excerpts.

Review reports under results/returns-single. To export and remove only the follow-up scratch boards after grading, run the following. The report and per-trial exported evidence stay on disk.

```sh
javac --release 21 -cp "$cpbench" -d target/returns/classes tests/returns/Cleanup.java
java -cp "$cpbench" Cleanup single
```
