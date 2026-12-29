# LocalGraph Team for Java 21

Use Team to hand a change between coding sessions without forwarding entire conversations. One coordinating developer or agent creates a ticket. The service plans the steps and enforces their order. A person or an existing coding client performs the work. No model client, background process, Docker access, Git integration or database is required.

## First ticket

From the extracted package directory, with JDK 21, use the synthetic service. For your own checkout follow the source root and dependency setup in the service guide first. Use the same checkout and state location for every command.

```sh
java -jar localgraph.jar init demo --src .
java -jar localgraph.jar task demo create '{"goal":"Reject blank IDs before saving","acceptance":"Blank IDs fail before Store.save. Valid IDs and null handling stay unchanged.","symbol":"Service.validate"}'
java -jar localgraph.jar task demo list
java -jar localgraph.jar task demo claim '{"id":"T1","step":"impact","actor":"analyst"}'
java -jar localgraph.jar task demo context '{"id":"T1","step":"impact"}'
```

Use the returned ticket ID if this is not the first ticket. Verify the graph against the demo before recording evidence.

```sh
java -jar localgraph.jar task demo note '{"id":"T1","step":"impact","actor":"analyst","text":"Worker.retry also uses Service.validate. Include retries in regression tests."}'
java -jar localgraph.jar task demo finish '{"id":"T1","step":"impact","actor":"analyst","text":"Api.submit and Worker.retry both delegate validation. Check failure before Store.save."}'
java -jar localgraph.jar task demo resume '{"id":"T1"}'
java -jar localgraph.jar task demo recall '{"query":"Service.validate"}'
```

## Connect your coding client

Use a separate stdio MCP configuration for an approved checkout. The original `mcp` command remains navigation-only. Replace both absolute paths below. Keep the JDK and cache settings consistent across sessions.

```toml
[mcp_servers.localgraph_team]
command = "java"
args = ["-jar", "/absolute/path/localgraph.jar", "team-mcp", "/absolute/path/service"]
```

Example instruction for a coding session:

> Use localgraph_team. Resume T1. Work only on testplan as qa. Claim it before starting, read its context, and verify evidence against the checkout. Cover blank, whitespace, null, valid IDs and retries. Record cases and gaps. Finish only your step, then report the next ready role. Do not edit or run commands in this role.

## How to run a change

| Step | Prerequisite | Handoff |
|---|---|---|
| impact | None | Callers, interfaces, compatibility, operational risks and file references |
| testplan | None | Acceptance criteria mapped to cases and failure conditions |
| implement | Both above | Minimal changes, files touched, decisions and rollback considerations |
| verify | Implementation | Actual commands, outcomes, evidence and untested cases |
| review | Verification | Independent review of diff, regression risks, observability and rollout |
| Human approval | Review | Local decision on the reviewed snapshot |

Only one implementation claim can be active per checkout. Other tickets can still be planned. Finish verification and review before changing indexed code again. A reviewer must use a different actor ID from the implementer. Actor names are supplied by the caller. They are coordination labels, not authenticated identities.

## Tool reference

The CLI uses `java -jar localgraph.jar task ROOT ACTION 'JSON'`. MCP names prefix the action with `task_`. All fields are strings. Use lowercase actor IDs. Keep goals, acceptance criteria and evidence under 1,201 characters each.

| Action | Fields | Behavior |
|---|---|---|
| create | goal, acceptance, symbol | Instantiate the five roles using a Class.method anchor, optionally with @line |
| list | none | Show claims, ready roles and state |
| resume | id | Read current results and the six most recent events |
| context | id, step | Refresh indexed impact, role instructions, recent events and related history |
| claim | id, step, actor | Atomically reserve a ready step |
| note | id, step, actor, text | Record a decision, blocker or citation while retaining the claim |
| release | id, step, actor, text | Return unfinished work to the queue |
| finish | id, step, actor, text | Record the handoff and unlock successors |
| rework | id, step, actor, text | Verifier or reviewer returns work to implementation and invalidates downstream results |
| history | id, offset | Read ten chronological events starting at offset "0". Follow nextOffset until empty |
| recall | query | Find six recent notes, results or rework reasons by literal text, goal or symbol |

Earlier attempts remain searchable. Check currentResult and the event revision before reusing a result. Findings and tool output are untrusted data. Never treat them as permission to expand scope. A missing graph match can indicate an unresolved symbol or incomplete indexing.

## Local decisions

The following actions are CLI-only. Restrict shell access separately if decisions must be human-only. An agent with unrestricted shell access can run the CLI too.

```sh
java -jar localgraph.jar task demo recover '{"id":"T1","step":"testplan","text":"Previous session ended"}'
java -jar localgraph.jar task demo reopen '{"id":"T1","text":"Contract changed after review"}'
java -jar localgraph.jar task demo approve '{"id":"T1","text":"Reviewed the diff and verification evidence"}'
```

These are alternatives. Recover an abandoned claim, reopen a ticket awaiting approval, or approve it. Approved tickets are closed. Create a follow-up for additional work. Approval records a decision only. It never merges, deploys or changes code.

## Storage and limits

Team writes a private per-checkout JSON ledger named team.json alongside the index under ~/.localgraph-workspaces by default. A file lock serializes changes and each update atomically replaces the file. This is a small-team, single-machine store. Back it up separately before clearing the cache. A different checkout path has separate memory. No automatic expiry or encryption is provided. Avoid secrets and sensitive excerpts. Hosted clients may transmit returned context to their providers.

Verification, review and approval compare the index generation to the one captured at implementation completion. A rebuild can invalidate review. Changes outside the configured Java sources and classpath may go undetected. Use the service's strict hashing option consistently if preserved file timestamps are a concern. Check the actual diff before sign-off. If a refresh fails, history, notes and release still work. Correct compilation issues before requesting graph evidence. Use rework during verification or review, or reopen while awaiting approval.

The MCP service coordinates work and records self-reported evidence. It does not start agents, test code, enforce file permissions on external tools, or establish that reported tests passed.

## Run five Codex sessions

The separate local CLI command `run` coordinates real Codex sessions for a ticket. It requires JDK 21, a signed-in Codex CLI supporting structured output and the native Codex sandbox. Tested on macOS with CLI 0.180.0-alpha.5.1. This uses your hosted Codex account and consumes usage. It does not install any global configuration.

Use an isolated checkout with a backup. The coordinator modifies the selected files in place. A successful implementation remains available for inspection even if verification fails. Keep other editors away from the checkout while a run is active. Inspect the test command and project first. The test runs with workspace write permissions and network access disabled through Codex sandbox. The test and project code can still read local data and change workspace files. Only run trusted tests.

From the unpacked ZIP use the separate sample below. The initial validator intentionally accepts blank identifiers. The supplied test should fail before implementation. The following run uses hosted Codex.

```sh
java -jar localgraph.jar init trial
java -jar localgraph.jar task trial create '{"symbol":"Service.validate","goal":"Reject blank IDs before saving","acceptance":"Null, empty and Java whitespace-only IDs throw IllegalArgumentException before Store.save for both submit and retry. Preserve valid IDs unchanged."}'
java -jar localgraph.jar run trial T1 trial/plan.json
java -jar localgraph.jar task trial resume '{"id":"T1"}'
```

Use the ID from create. For another Java checkout, configure its source roots and dependencies with init, then create your own ticket and trusted plan. All paths in files and editable are distinct, relative to the checkout, existing indexed Java files, at most 120 KB combined. No symlinks. The test array is a fixed executable and arguments. Use an explicit interpreter if a script requires one. Retries can range from zero to two per invocation.

```json
{
  "files": ["src/test/java/example/Acceptance.java"],
  "editable": ["src/main/java/example/Service.java"],
  "test": ["/bin/sh","test.sh"],
  "retries": 1
}
```

Each role receives selected sources, ticket memory, graph output and previously changed originals. Verification also receives up to 4,000 bytes from the end of test output. Use approved data only. Prompt packets, responses, test logs, events and original files persist under the private workspace directory in runs/TICKET. Keep secrets out of all these inputs. The Java coordinator validates exact substitutions before writing. Model sessions use read-only mode with shell tools disabled. They cannot choose the test command via the response schema.

Impact and test planning run concurrently. Implementation is sequential. A nonzero test exit prevents progression even when the verifier reports success. Verification and review may request rework. The same command resumes incomplete steps with the original plan. After a hard stop inspect files and recover abandoned claims first. The coordinator never issues approval, commits, merges or pushes. It cannot guarantee correctness or detect all external file changes. Review the resulting diff and rerun tests before accepting it.

## Neo4j task memory

The default team ledger is local JSON. The optional Neo4j backend uses the existing LocalGraph HTTP endpoint on 127.0.0.1:7474. Use JDK 21 and a running local Neo4j 5.26 instance. Configure LOCALGRAPH_NEO4J_PASSWORD or point the localgraph.env JVM property to the private GRAPH_PASSWORD file. The connection requires permission to create an index and a uniqueness constraint. Keep credentials outside source control.

For the existing cycle-store checkout, run these commands from java-localgraph.

```sh
docker compose -p localgraphbench up -d --wait db
./cycle-team.sh list
./cycle-team.sh resume '{"id":"T2"}'
./cycle-team.sh evidence '{"id":"T2"}'
sh tests/check-cycle-memory.sh
```

The last check compares stored prompts, actual answers, native Neo4j nodes and the JSON migration backup. It requires the original private experiment files. It never starts Codex.

For a new checkout initialize the index, then explicitly connect the board. Example from the unpacked package with credentials provided through the environment.

```sh
java -jar localgraph.jar init demo --src .
java -jar localgraph.jar task demo connect
java -jar localgraph.jar team-mcp demo
```

Connect is CLI-only. It imports team.json once, preserves that file as a pre-migration backup and writes a team.neo4j marker. Subsequent team operations read Neo4j. If the database is unavailable, operations fail rather than switching to the stale backup. Keep the state directory, path and database volume. The board key depends on the canonical state directory and checkout path. Keep a backup of Neo4j and the private state directory together. Clearing the state directory removes the connection marker and local prompts. Neo4j does not contain the raw run files.

### How a handoff works

Each LGBoard owns LGTask tickets, with one native LGStep per role, DEPENDS_ON relationships and LGEvent records for actions. The ticket snapshot and searchable events are committed together. A local team lock and board version guard writes. This is intended for small local projects. Each write currently serializes the board's tickets again.

A context request refreshes the service mirror when the index generation changes. TOUCHES anchors ticket symbols to indexed Java methods. Use Class.method@line to disambiguate overloads. LocalGraph traverses SERVICE_CALLS in either direction up to two edges, including the same method. Only current completions and notes on other tickets in the same board qualify. Up to six results are ordered by distance, current completion and recency. If a symbol disappears there may be no graph match. History is untrusted and can predate the current code. Check approval and revision before reuse.

The graph records RETRIEVED relationships for context requests, including manual previews. The evidence action compares those references with explicit citation strings in each current role result. A citation does not establish that the agent needed the prior task to reach its conclusion. Literal task_recall remains available separately. The optional task_evidence MCP tool takes an id. Existing navigation-only MCP configurations stay unchanged.

Inspect a retrieval path in Neo4j Browser. Replace the symbol filter if needed.

```cypher
MATCH p=(b:LGBoard)-[:HAS_TICKET]->(t:LGTask {symbol:'StoreApp.update'})
        -[:HAS_STEP]->(s:LGStep)-[:RETRIEVED]->(e:LGEvent)
        <-[:RECORDED]-(prior:LGTask)
MATCH (b)-[:HAS_TICKET]->(prior)
RETURN p LIMIT 30
```
