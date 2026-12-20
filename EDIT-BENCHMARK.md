# Java service editing benchmark

[Measured comparisons and individual patches](results/edits/REPORT.md) · [Identical instructions and task prompts](tests/edits/Edits.java) · [Acceptance tests](tests/edits/Acceptance.java)

## Question

Does LocalGraph reduce the number of tokens Codex processes while implementing and testing a change? This experiment uses MCP only. There is no prompt hook, graph preloading, prior conversation, task memory or Markdown handoff. The normal agent tools remain available. The MCP conditions explicitly ask for an initial lookup. They measure the cost when the graph is used. Automatic tool selection is a separate question.

## Fixture

The runner extracts 13 customer-service production files from [PetClinic Microservices](https://github.com/spring-petclinic/spring-petclinic-microservices/tree/68549f192d730d9967c6fcde58cdcbb1ffb07e8c/spring-petclinic-customers-service) using the [pinned file list](results/spring/clinic.files). It includes controllers, request and response records, mapping code, entities and repositories. Each run gets a fresh Git repository containing the same sources, a [smoke test](tests/edits/Smoke.java), a local Makefile and a build output exclusion. The runner checks the starting Git tree across all trials. Temporary edits never touch the original checkout.

The fixture uses JDK 21 and the previously approved [local classpath](results/spring/deps.sha256). It excludes the Boot entry point and metrics setup. The smoke test checks a bidirectional entity relationship and a normal owner display. All inputs must pass the smoke test before each session. No database, running services, annotation processors, external build or upstream test suite are involved. This is a small service slice with hand-written acceptance tests. Extrapolation to large services and extended sessions requires further evidence.

## Modes

* **source** uses the agent's ordinary file tools with no LocalGraph server registered for this run.
* **current** uses the packaged [single-service MCP](SERVICE.md) with its standard navigate tool. It can supply declarations, references and graph relationships.
* **slices** is an experimental [read-only server](tests/edits/EditServer.java) using the same graph. It accepts class names, selects [source excerpts](tests/edits/Slices.java) from indexed files and follows directly adjacent callers and callees at file granularity. It removes package and import lines, blank lines and standalone comments. The response budget is 9,500 characters plus a possible truncation message. This adapter lives only under tests. The installed MCP behavior and Codex configuration are unchanged.

The same task text is sent to all three modes, including the conditional instruction to use navigate first when available. The method of implementation is left to the agent. There is no instruction to minimize tokens or skip verification. Each session uses Codex CLI, gpt-6.3-astra, low reasoning effort, --ephemeral, --ignore-user-config, --no-subagents and workspace-write. Only the public staged checkout is designated as the working directory. The first round rotates the starting mode across the three tasks. The second reverses both task and mode order. Sessions run serially. Provider cache hits and server load are uncontrolled.

An unscored pilot revealed Python snippets used as editors and a missing read-only declaration on the experimental MCP tool, which resulted in a rejected tool call. The pilot was stopped during its fourth session. The scored protocol explicitly restricts editing to patches or shell redirection and declares both tools read-only. The implementation, runner and tests use Java 21. Scored summaries include an interpreter-name check against visible commands.

## Independent verification

The visible smoke test alone is insufficient. The [auditor](tests/edits/EditChecks.java) saves each production diff, verifies the permitted edit scope and applies that diff to a fresh copy. It recompiles the result together with a separate acceptance program never supplied in the trial checkout. Each task must fail on the untouched source. A successful run requires a zero agent exit, an observed successful make test, only intended production Java edits, and successful independent smoke and behavior tests.

| Key | Change | Acceptance coverage |
|---|---|---|
| type | Reject an unknown pet type before mutating data | Missing ID in exception, unchanged owner collection and existing pet, no save on failure, missing owner and pet error precedence, valid writes |
| chip | Carry an optional microchip value through request, entity, create, update and detail flow | JPA column annotation, accessor contract, whitespace and null handling, old request constructor, values observed through repository doubles |
| name | Share owner display-name formatting across two consumers | Stripped names, null and blank components, missing owners, preservation of stored names and other response fields, string output |

Checks exercise public behavior with in-memory repository proxies. They do not prove every design constraint or production behavior. In particular the JPA check cannot establish whether an existing database schema permits a write. The patches are included for human review.

## Accounting

* Codex turn usage supplies input, cached input and output. Total is input plus output. Cached tokens are a subset of input. Reasoning tokens are included in output. No duplicate subtotals are added.
* The paired percentages compare a mode to source on the same task and round. The reported median is the middle pair average across six percentages. A positive percentage indicates a reduction. Aggregate savings compare arithmetic means. All scored trials are retained.
* Agent calls count completed top-level tool_call events, including discovery. A single event may contain several operations. Shell, patch and MCP events are counted separately, never added to the top-level total. The audit detects common search or listing commands by pattern, so read counts are approximate. Nonzero shell exits include ordinary search misses.
* Local jtokkit CL100K counts estimate returned shell text and MCP content. They cannot measure exact billed tokens for an individual turn or determine the cost of discovery in isolation. The Codex CLI reports usage for the whole task. Its visible event sequence provides evidence about repeated reads and retries.
* Elapsed time starts immediately before launching Codex and ends after exit. It includes in-session tool startup, model calls, editing and make test. Initial index creation, staging and independent evaluation are separate. A fresh index is built for every graph trial. It is not assumed to be free.
* There are only two repetitions per task. The six matched comparisons are descriptive. They are not six independent repositories. Reported thresholds are the proposed engineering goals. They are not statistical significance tests.

## Replay

Run in java-localgraph with the existing full Java 21 installation and libraries. No new downloads are made by these targets. The public PetClinic Git object and previously staged Spring JARs must already be present.

* `make edit-report` regenerates the tables from committed run summaries and audits without inference.
* `make edit-check` independently reapplies the saved patches, runs tests, and checks the original public source tree and negative controls. This works without personal transcripts or provider access.
* `make edit-trials` runs missing sessions with hosted Codex, then audits and summarizes. Preserve results/edits in a separate location before a full rerun. An interrupted run can continue in the same working directory with its target/edit-scored state. Raw logs and working copies stay in the ignored target directory.

The package and other benchmark suites are unaffected. No trial uses private customer data.
