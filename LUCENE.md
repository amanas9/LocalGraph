# Apache Lucene dependency benchmark

[Three-way results](results/lucene/REPORT.md) · [Prompt](results/lucene/prompt.txt) · [Independent answer key](results/lucene/expected.json) · [Index statistics](results/lucene/index.json) · [Apache source revision](https://github.com/apache/lucene/tree/884954006de769dc43b811267230d625886e6515)

## Source scope

The sparse checkout at target/lucene uses Apache Lucene 10.1.0. The benchmark stages 2,295 Java sources from core (1,118), analysis/common (568), queries (164), facet (100), sandbox (89), queryparser (249) and demo (7). It compiles the shared source set on the Java 21 classpath without Gradle, module descriptors, resources, tests, or the demo/facet examples that require expressions. This measures source dependency navigation across real module directories. It does not test a packaged Lucene distribution, JPMS access or runtime dispatch.

SCIP Java 0.14.2 produces a local binary index. The Java importer groups occurrences by file, resolves calls against javac and retains matched method declarations and call sites in a dedicated Neo4j scope. Full occurrence data stays in the local index. Document-local identifiers in anonymous classes are matched using the declaration token and range. There are 23,749 matched methods and constructors, 50,863 internal call sites and 6,602 sites crossing module boundaries. These counts describe the imported subset. Source references alone do not count as calls.

## What the five questions test

| Task | Starting point | Result filter | Maximum hops | Expected declarations |
|---|---|---|---:|---:|
| A | Upstream impact of phrase analysis in QueryBuilder | Query parser module | 5 | 12 |
| B | Upstream impact of DocumentsWriter.updateDocuments | Outside core | 8 | 12 |
| C | Downstream dependencies of SearchFiles.addSemanticQuery | Core analysis package tree | 6 | 10 |
| D | Downstream dependencies of DrillDownQuery.term | Core utility package tree | 5 | 9 |
| E | Downstream dependencies of SpanNearBuilder.getSpanQuery | Queries module | 2 | 2 |

The tasks were chosen after inspecting the repository and graph to exercise cross-module traversal. A separate javac-only scanner resolves invocations and constructors without SCIP or Neo4j. A breadth-first search computes shortest distances. Both MCP modes must match all 45 expected file, declaration line and distance triples before trials start. Both implementations use javac for Java semantics. This is a check on indexing, traversal and scoring, not a second independent Java compiler.

An exact answer requires every expected triple with no extra entries or duplicates, regardless of order. Partial matches are also counted. File stems are sufficient for these five answer sets, but can collide elsewhere. Direct calls have depth one. Explicit constructors, methods of anonymous classes and overloads count. Implicit calls, callbacks via external frameworks, method references and speculative runtime targets are excluded. An anonymous subclass's implicit super invocation is excluded. Filters apply to final results, leaving intermediate modules traversable.

## Comparison protocol

Nine fresh read-only Codex sessions use the same public sources, prompt, requested model gpt-6.3-astra, low reasoning effort and default cache policy. Source reads are available in every session. The CLI ignores user configuration, disables subagents and enables only the selected benchmark MCP server when appropriate.

1. Baseline uses conventional shell search and targeted source reads.
2. Classic provides one graph operation per MCP call with names, paths, declaration lines and minimum distances.
3. Batch groups up to ten lookups into one MCP request and one Neo4j HTTP transaction. It returns compact results in input order.

Both graph modes support the same depth and path filters. The Lucene graph stores call edges and has no general references tool. Unlike the earlier Gson tasks, all five tasks are navigation questions. Codex performs no edits. The prompt allows ordinary search tools but excludes custom analysis scripts. Results compare these workflows on the same question set rather than different repository workloads.

The order rotates from baseline, classic, batch to classic, batch, baseline to batch, baseline, classic. The primary consistency check compares total provider tokens for each paired round and checks exact correctness. Input already includes cached tokens. Output includes reasoning where reported. Server setup within the Codex session is part of provider usage to the extent the service counts it. CLI startup is timed. Local checkout, staging, indexing and scoring are outside session timing. See index.json for the one-time build cost. Counts are not prices. Backend version, cache state and model choices may vary. Tool call events can contain multiple commands or MCP operations.

## Reproduce locally

From java-localgraph, with the bundled libraries, Java 21, Docker Desktop and the existing .env, run the following commands individually.

```sh
docker compose -p localgraphbench up -d --wait
make lucene-index
make lucene-check
make lucene-trials
make lucene-report
make lucene-codex
```

The approved sparse clone is already present. Only if restoring a missing checkout, use the following commands before indexing.

```sh
git clone --depth 1 --branch releases/lucene/10.1.0 --filter=blob:none --sparse https://github.com/apache/lucene.git target/lucene
git -C target/lucene sparse-checkout set lucene/core/src/java lucene/analysis/common/src/java lucene/queries/src/java lucene/sandbox/src/java lucene/queryparser/src/java lucene/demo/src/java lucene/facet/src/java
```

The index command regenerates the answer key and replaces only the Lucene revision scope in batches. Avoid querying it during replacement. A failed import can be rerun. The trials command consumes signed-in Codex usage and replaces the saved Lucene summaries. For a summary-only offline recalculation run just `make lucene-report`. Each saved JSON contains the final answer, usage, scores and MCP operations. Raw events and staged copies stay under ignored target directories. The existing Gson results are separate.

## Explore

In a fresh Codex session ask localgraph_lucene to use batch_paths with these arguments.

```json
{"queries":[{"op":"impact","name":"DocumentsWriter.updateDocuments","prefix":"!core/","depth":8},{"op":"trace","name":"SpanNearBuilder.getSpanQuery","prefix":"queries/","depth":2}]}
```

Use detailed tools for source paths. For a graph visualization open [Neo4j Browser](http://127.0.0.1:7474/browser/) and run this query.

```cypher
MATCH p=(a:JavaMethod)-[:LG_CALLS*1..8]->(b:JavaMethod {name:'DocumentsWriter.updateDocuments'})
WHERE b.scope STARTS WITH 'apache/lucene@' AND a.name='TaxonomyMergeUtils.merge'
RETURN p LIMIT 5
```

## Recorded run

Both graph workflows used fewer total tokens than conventional search in every round. Batch saved 56.1–60.6% against search and 6.1–22.4% against detailed graph calls. It used one MCP request per session and no shell reads. The detailed graph used five MCP calls per session. Conventional search used five or six shell commands, including grouped reads. The graph reduced both visible text and outer tool calls. Per-request usage is unavailable, so these results do not isolate their individual contributions.

All three conventional runs missed ReindexingEnrichedDirectoryTaxonomyWriter.reindexWithNewOrdinalData at line 87. It invokes the inherited addCategory method at line 101 and reaches DocumentsWriter.updateDocuments in seven hops. One run also missed TaxonomyMergeUtils.merge and included two extra Analyzer constructors. Both graph modes matched every expected result in every session.

Indexing took 8.258 seconds for SCIP, 4.337 seconds for the Java join and 2.091 seconds to load and check the graph. These timings exclude preparation and the independent oracle. The repeated trials measure stability for one selected task set only. They do not establish the same savings for edits, unfamiliar tasks, interactive sessions exposing multiple servers or all of Lucene.

The registered server localgraph_lucene uses both modes. The [integration checks](results/lucene/checks.txt) include a live Codex call. To restore a missing registration after a move, run from java-localgraph with the JDK 21 JAVA_HOME set.

```sh
codex mcp add localgraph_lucene -- "$JAVA_HOME/bin/java" "-Dgraph.home=$PWD" "-Dgraph.scope=apache/lucene@884954006de769dc43b811267230d625886e6515" "-Dgraph.mode=both" -cp "$PWD/target/classes:$PWD/lib/*" Server
```
