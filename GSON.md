# Google Gson on LocalGraph

[Measured results](results/gson/REPORT.md) · [Prompt](results/gson/prompt.txt) · [Graph evidence](results/gson/index.json) · [Source revision](https://github.com/google/gson/tree/2ce6a6106c22bf0cce2e39f68b0da2f117d6e66b)

## Explore the graph

Open [Neo4j Browser](http://127.0.0.1:7474/browser/) and connect to `bolt://127.0.0.1:7687` as `neo4j` using the value after GRAPH_PASSWORD= in the ignored .env file. Select the neo4j database. Run the following and select Graph view. The 14 call sites come from five methods. Select a relationship for its source line and dispatch type.

```cypher
MATCH p=(a:JavaMethod)-[:LG_CALLS]->(b:JavaMethod {name:'JsonReader.checkLenient'})
WHERE a.scope STARTS WITH 'google/gson@'
RETURN p
```

In a fresh Codex chat ask “Use localgraph_gson impact on ReflectiveTypeAdapterFactory.getFieldNames.” The expected methods are getBoundFields and create. The original localgraph server still serves the synthetic fixture. Both use the same database with separate revision scopes.

## Reproduction

The approved clone lives at target/gson, pinned to gson-parent-2.10.1. The original working tree stays clean. If missing, restore it with `git clone --depth 1 --branch gson-parent-2.10.1 https://github.com/google/gson.git target/gson`. Run these commands from java-localgraph on this Mac with Docker running. The two trial commands use the signed-in Codex account and consume usage. Only the public source copies are benchmark workspaces. Replays overwrite the corresponding result summaries.

```sh
docker compose -p localgraphbench up -d --wait
make gson-baseline
make gson-index
make gson-graph
make gson-report
make gson-check
```

Run only `make gson-report` to recalculate the saved summary offline. The persistent Codex server uses the same absolute command as localgraph with the additional JVM argument `-Dgraph.scope=google/gson@2ce6a6106c22bf0cce2e39f68b0da2f117d6e66b`. The final check verifies both registrations.

## Protocol and limitations

The Java 21 harness stages Gson core production sources for classpath compilation. It excludes module-info.java and substitutes version 2.10.1 in the upstream GsonBuildConfig template. Of 80 Java inputs, five package-info files have no indexed occurrences. The verified rebuild took 2.459 seconds for SCIP and javac plus 7.987 seconds for indexes, replacement and validation on a running database. An earlier attempt exposed a generic declaration matching bug. The corrected importer excludes type parameter definitions and verifies all five task targets. Costs describe the successful rebuild only. The graph captures matched compile-time call sites in method bodies. Initializers, dynamic targets and unresolved symbols can be missing.

Three fresh Codex sessions per arm ran sequentially with conventional search first. Each session received the identical five-part prompt, clean staged sources and workspace-write sandbox. Codex CLI 0.179.0-alpha.5.1 requested gpt-6.3-astra with low reasoning effort and default context and cache behavior. The backend snapshot and cache state were not pinned. All sessions ignored user configuration. Only graph runs received explicit MCP configuration. One preliminary CLI launch stalled on stdin before thread creation and timed out without a model turn or usage. The runner now closes stdin.

Each JSON summary stores provider-reported usage, elapsed time, completed event counts, MCP calls, answers and checks. Input includes cached tokens. Output includes reasoning, reported as zero. Timings include CLI startup and model interaction through exit. Setup outside the session, compilation and tests are separate. All six edits matched the exact five-line substitution, compiled under Java 21 and passed record round-trip and quoted, escaped and nested JSON skipping checks. The full upstream Maven test suite was outside this dependency-free run.

Raw CLI events stay under ignored target directories. Repeated calls are counted. All 16 Gson MCP operations completed. The model could also inspect source. There was no enforced tool budget. The sample is small, individual ranges overlap and the two arms ran in blocks. The measured increase in total tokens does not establish a general cost difference. No price conversion or break-even estimate is justified by these trials.

## Why the agent used more tokens

[Token audit](results/gson/AUDIT.md) reconciles the saved session totals. Run `make gson-audit` with the original local timing and event files. The CLI supplies one usage record per session here, so neither schema overhead nor the exact marginal cost of each operation is observable.

The graph runs returned about half as much visible tool text. They used 14 outer tool calls versus 11. Every three-call session was conventional. Among the five-call sessions the conventional run actually had the highest total, with two extra rename commands to handle backup files. This pattern is consistent with repeated context during additional tool rounds and does not isolate a causal MCP cost.

All three graph runs also searched source for some of the same methods. Graph trials 2 and 3 followed the upstream chain via three callers queries instead of one impact query. These were sometimes grouped in a single outer call. The edit also introduced variability unrelated to navigation. Despite the Java-only prompt, the CLI used shell editing tools and graph trial 2 included a Perl substitution. All checked-in implementation and tests are Java 21.

For a controlled follow-up, split navigation from editing, run the edit in the Java harness, interleave arms, and compare one batched graph lookup against batched source search. Measure full usage again before claiming agent savings.
