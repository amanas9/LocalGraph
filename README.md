# LocalGraph for Java 21

[LocalGraph Team · task planning, agent handoffs and memory](TEAM.md)

[End-to-end Java edit benchmark](results/edits/REPORT.md) · [Protocol and replay](EDIT-BENCHMARK.md)

[Single-service Java 21 package and setup](SERVICE.md) · [Service benchmarks](results/service/REPORT.md)

[Spring startup, memory and handoff tests](SPRING.md) · [Measured Codex results](results/spring/REPORT.md)

[Apache Lucene cross-module results and replay guide](LUCENE.md)

[Google Gson benchmark and Neo4j Browser guide](GSON.md)

[Measured results](results/REPORT.md) · [Graph checks and Codex response](results/verification.txt)

This Mac runs Java 21 stdio MCP servers backed by a local Neo4j Community database. The instructions below cover the synthetic example at commit `5e64882444e1bb1c69473c65fb248a9774c5198d`. Its offline benchmark requires no GitHub checkout or hosted inference. The Gson and Lucene guides cover separate public sources and measured Codex sessions. None of the servers scans the active Codex workspace.

## Reproduce on this Mac

Run from the extracted handoff root with Docker Desktop running.

```sh
shasum -a 256 -c SHA256SUMS
cd java-localgraph
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$PATH"
javac -version
docker compose -p localgraphbench config --quiet
docker compose -p localgraphbench up -d --wait
make benchmark
make codex-check
```

The initial setup created a mode 600 ignored .env with a random GRAPH_PASSWORD. Keep it with this volume. For a completely new installation with a fresh volume only, create the file before Compose with `(umask 077 && set -C && printf 'GRAPH_PASSWORD=%s\n' "$(openssl rand -hex 24)" > .env)`. Never reset credentials on an existing volume. Use `docker compose -p localgraphbench stop` to stop without deleting data. The HTTP and Bolt endpoints bind to 127.0.0.1. Browser access is at http://127.0.0.1:7474.

The Makefile uses the existing JDK and bundled libraries. No dependency resolver is invoked. A Git clone alone omits lib, the original generated indexes and credentials. Preserve the complete handoff. The pinned scip-java 0.14.2 binary matched GitHub release SHA-256. Jackson 2.18.0 and jtokkit 1.1.0 matched Maven Central SHA-1 sidecars. SHA256SUMS contains the local transfer hashes. The tested Docker image was neo4j:5.26-community with digest sha256:1d8d184679210c332c1ce719bc6b4d17dbed03ee80c419d0c10296fe6ecf3fd5. The Compose tag can move.

## Codex

The global server name is `localgraph`. Check with `codex mcp get localgraph`. A fresh Codex session can ask “Use localgraph callers on Service.validate.” Expect Api.submit and Worker.retry. The verification client uses Codex app-server, starts an ephemeral read-only thread and calls mcpServer/tool/call directly without a model turn. If relocating the project, rebuild and update the absolute paths. For an unregistered name use the following from java-localgraph after setting JAVA_HOME as above.

```sh
make build
codex mcp add localgraph -- "$JAVA_HOME/bin/java" "-Dgraph.home=$PWD" -cp "$PWD/target/classes:$PWD/lib/*" Server
make codex-check
```

Tools accept one string field `name`. Use search for a method substring, then callers, callees, impact, trace or references with Class.method or the full SCIP id. References include declarations. Traversals return distinct reachable methods by shortest depth up to eight hops, excluding cycles. They show reachability, not every possible path. Output is capped at 50 rows plus a truncation marker. The tool interface exposes only fixed parameterized reads. The database account in the local .env also supports the separate importer and has administrative access.

## Measurement protocol

* The Java runner extracts the same Git objects into fresh temporary directories under target. Each suite has four read tasks followed by an isolated rename. The next suite starts from untouched sources. Git uses its Java function matcher with grep -p for incoming calls, targeted return-line searches for outgoing calls and a qualified call/declaration search for the rename. These deterministic strategies assume the fixture's single-method class layout. The answer key checks results after navigation.
* The conventional arm runs first. Verify regenerates SCIP in a separate copy and uses javac Trees to join method definitions and invocation ranges to resolved symbols. Only matched internal methods create edges. External or missing targets are omitted. Virtual edges identify compile-time declarations. No runtime dispatch inference is attempted. Local symbol IDs include the document. The importer expects typed ranges emitted by the bundled indexer and standalone Java sources. Each atomic replacement is restricted to LG21 nodes in its repository/revision scope.
* The separate 33-file validation fixture checks branching, overloads, constructors, virtual dispatch, bounded traversal and replacement with a smaller reindex. It contributes no benchmark tokens. The primary suite checks seven edges and an unused method. Both rename runs use identical diff, Java 21 compilation and assertion checks including Ledger.save and null handling.
* Each arm runs four suites. JSON files contain prompts, expected and observed answers, requests, exact response strings, counts and elapsed milliseconds. Token counts use countTokensOrdinary independently on each Git/compile/test stdout and stderr response or compact MCP result JSON, including content wrappers. Empty responses count as zero. Setup counts the two MCP discovery results once from setup.jsonl. No transport envelopes, request tokens, prompts, harness bookkeeping, model output, reasoning, cache usage or billing are measured. A Codex client may expose a different representation. Errors abort the run. Treat partial results as invalid.
* Times exclude staging, process setup outside tasks, discovery, graph construction and harness initialization. Verification timings reflect an already running database. Four suites share one server. The projected crossover assumes the same task mix and discovery cost. The ten-file fixture is too small to predict production savings.
* Run `make report` to recount existing evidence offline. Run `make verify` to regenerate the graph and rerun integration tests. The full benchmark overwrites results and creates new ignored temporary directories. It leaves the original handoff files untouched.
