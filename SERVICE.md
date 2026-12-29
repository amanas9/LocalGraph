# LocalGraph for one Java 21 service

[LocalGraph Team · task planning, agent handoffs and memory](TEAM.md)

This package indexes one checkout with one or more source roots. It bundles the SCIP Java v0.14.2 compiler plugin and Jackson 2.18.0. You need a **full JDK 21** and the service’s existing local compile dependencies. No installer, build script, repository hook, database or model is required for local queries.

## Smoke test

Unpack the ZIP outside the service. From the extracted directory run the following in a terminal using JDK 21.

```sh
java -version
javac -version
java -jar localgraph.jar init demo --src .
java -jar localgraph.jar ask demo 'Who calls Service.validate?'
```

Expect Api.submit and Worker.retry. The demo is synthetic. Keep the lib directory next to localgraph.jar.

## Connect one checkout

Set the path to the service and a directory of approved dependency JARs. Use the actual compile classpath for the selected modules. The examples assume a macOS or Linux shell.

```sh
LG="$PWD/localgraph.jar"
ROOT="/absolute/path/to/service"
java -jar "$LG" init "$ROOT" --src src/main/java --libs /absolute/path/to/dependency-jars
java -jar "$LG" sync "$ROOT"
```

* Omit --libs for JDK-only code. Use repeated --jar options or --classpath-file for an existing list of JAR paths, one per line or separated by the system path separator. Relative entries resolve from the list’s directory. The list and --libs directory are expanded at init. Run init again after changing membership.
* With no --src, init selects src/main/java and src/test/java if present. Add the test dependencies to enable test impact queries. Only tests in the selected sources are searchable. With explicit roots, specify every directory you need. For example, use `--src core/src/main/java --src web/src/main/java --src web/src/test/java`. Use one mutually compatible classpath. Duplicate classes and separately compiled JPMS modules are unsupported.
* No Maven or Gradle code runs. Annotation processors are disabled. For Lombok or generated sources supply a compatible existing generated source tree and dependencies. If the selected sources cannot compile, indexing stops. Fix the classpath or source error and run sync. Avoid treating partial selections as complete service coverage.
* The compiler emits private cached classes, SCIP shards and a portable JSON graph snapshot in a per-checkout subdirectory of ~/.localgraph-workspaces. To use a designated private directory, pass `-Dlocalgraph.state=/absolute/path` before -jar in **every** command and the MCP settings. Keep it outside the checkout. The cache contains code-derived data. Do not commit, share or sync it to cloud storage.

## Ask questions

```sh
java -jar "$LG" ask "$ROOT" 'Who calls OrderService.create?'
java -jar "$LG" ask "$ROOT" 'Which endpoints call OrderService.create?'
java -jar "$LG" ask "$ROOT" 'trace OrderService.create 3; references OrderService.create'
java -jar "$LG" ask "$ROOT" 'Which tests are affected by OrderService.create?'
java -jar "$LG" ask "$ROOT" 'beans OrderService'
java -jar "$LG" ask "$ROOT" 'GET /orders'
java -jar "$LG" shell "$ROOT"
```

The shell keeps the graph resident. Enter one question per line and type quit to leave. Each question checks the checkout. For simple lookups use search Class, definition Class.method, callers, trace, impact, references, tests, endpoints or beans. The rule-based router uses these words and method names. Specify Class.method@line to select an overload. If several classes share that name and line, inspect the reported files. Ask up to five independent questions separated by semicolons. Numeric prefixes are minimum call distances. References include definitions. Results are bounded to 30 rows per question, 6,000 characters per batch and eight hops.

Calls use SCIP method identities at explicit Java invocation sites. Tests are statically reachable test-source methods or recognized JUnit methods. Reflection, proxy dispatch, execution coverage, inheritance dispatch and runtime configuration require source verification. Injection reports inferred candidates from annotated components, direct interfaces, constructors, annotated fields and methods, and direct Spring Data interfaces. It does not evaluate qualifiers, profiles or factories. Route discovery handles common Spring MVC annotations on classes and methods. Multiple paths, composed mappings and request conditions need manual verification. No cross-service traversal occurs.

## Use with Codex

For a low-token first question, run `java -jar "$LG" prompt "$ROOT" 'Which endpoints call OrderService.create?'`. It prints the relevant graph evidence followed by the question. Review it locally before sharing with an approved agent. For continuing work, resume the existing Codex thread.

For interactive use, start Codex inside the chosen service with a session-specific server setting. Absolute paths below must not contain single quotes. This leaves the global Codex configuration unchanged. The command uses the local JDK 21 java executable on PATH.

```sh
JAVA_BIN="$(command -v java)"
cd "$ROOT"
codex -c "mcp_servers.localgraph_service={command='$JAVA_BIN',args=['-jar','$LG','mcp','$ROOT']}"
```

Ask Codex to use localgraph_service.navigate and batch related questions with semicolons. Discovery and extra agent turns consume tokens. A simple search can cost less. The default mcp server accepts questions only. It cannot switch checkouts or execute arbitrary commands. It automatically refreshes its own cache and never edits source files. Use one server for this service only. For an office deployment retain your organization’s required Codex settings and use an approved client configuration. Hosted agents may send tool output and source context to a provider. Use local ask or shell if such transmission is prohibited.

## Updates and recovery

The normal change check compares path membership, file identity, size and modification time. It includes new untracked Java files in selected roots and skips symlinks. If editors preserve metadata, use `-Dlocalgraph.strict=true` consistently for content hashing. Existing classpath JAR changes trigger a full rebuild. For changes not caught by metadata, use `java -jar "$LG" rebuild "$ROOT"`.

Body-only edits recompile changed files against cached classes and rebuild the in-memory lookup tables. Declaration changes, additions and deletions trigger a clean compile. The process uses a per-checkout lock and publishes a complete generation atomically. If refresh fails, queries report the failure and retain the prior generation on disk. Rebuild after suspected cache damage. Close agent sessions before removing a private cache. Optional Team mode keeps its task ledger alongside the index.

## Optional Neo4j view

The local snapshot handles queries. To explicitly publish the current service’s methods and call edges into a running local Neo4j database, supply the neo4j account password through LOCALGRAPH_NEO4J_PASSWORD or use `-Dlocalgraph.env=/private/file` containing a single GRAPH_PASSWORD entry. Keep credentials outside the checkout.

```sh
java -Dlocalgraph.env=/private/file -jar "$LG" mirror "$ROOT"
```

The command targets the existing loopback Neo4j HTTP port 7474. It updates the LocalGraphServiceMethod nodes and SERVICE_CALLS relationships in this checkout’s hashed scope. Repeat after changes. In Neo4j Browser substitute the printed scope in the query below.

```cypher
MATCH p=(a:LocalGraphServiceMethod {scope:'SCOPE'})-[:SERVICE_CALLS]->(b)
RETURN p LIMIT 50
```

## Package contents

The demo contains ten synthetic Java sources. The package includes the unmodified scip-plugin.jar extracted from the existing scip-java v0.14.2 distribution, its distribution license, and Jackson annotations, core and databind 2.18.0 with embedded licenses and notices. No project dependencies, application caches, account configuration, credentials, private sources or benchmark logs are included.
