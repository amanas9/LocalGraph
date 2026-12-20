# Spring navigation on Java 21

[Measured results](results/spring/REPORT.md) · [Per-run usage and answers](results/spring/runs/) · [Checks](results/spring/checks.txt)

## Ask a question locally

Run these from java-localgraph. This Mac already has compiled classes and both snapshots. No Docker, hosted inference, source scan or reindex is needed for an offline lookup.

```sh
make ask SITE=clinic Q='impact VisitRepository.findByPetIdIn 3'
make resume SITE=clinic
make ask SITE=spring Q='trace DefaultListableBeanFactory.determineDefaultCandidate 2'
make context SITE=spring Q='impact DefaultListableBeanFactory.determineDefaultCandidate 2 sameFile;references DefaultListableBeanFactory.determineDefaultCandidate'
```

Use impact for callers, trace for callees and references for uses including the declaration. Depth defaults to one and goes up to six. The optional sameFile filter applies to returned locations. Use ask for file paths, method names and hop counts. The compact context command deduplicates line numbers across files, so it can hide distinct locations. Resume repeats the last ask for the chosen pinned revision. It saves only the commands. It cannot restore a model conversation. Missing or ambiguous roots and answers over 80 rows return a status. Overloaded methods encountered along a path retain separate SCIP identities.

To expose the offline lookup tool to Codex for one session, run the following with an isolated public working directory. Avoid adding both servers to every chat. The benchmark passes the same MCP settings per process and leaves global configuration alone.

```sh
home="$PWD"
scope=bench-spring@502b31a7f2b9710571bf973249ccb90c413982d0
jdk="$(/usr/libexec/java_home -v 21)"
cd target/spring-public
codex --ignore-user-config -s read-only -c "mcp_servers.localgraph_bench={command='$jdk/bin/java',args=['-Dgraph.mode=snapshot','-Dgraph.home=$home','-Dgraph.scope=$scope','-cp','$home/target/classes:$home/lib/*','Server']}"
```

For PetClinic use target/clinic-public and bench-clinic@68549f192d730d9967c6fcde58cdcbb1ffb07e8c. The tool only covers the pinned selections below. The interactive Codex client can send included context to the model provider.

## Coverage and one-time preparation

* [Spring Framework v6.2.8](https://github.com/spring-projects/spring-framework/tree/502b31a7f2b9710571bf973249ccb90c413982d0) supplied [2,934 production files](results/spring/spring.files) from AOP, Beans, Context, Core, Expression, TX, Web and WebFlux. Optional integrations with missing dependencies are excluded. The graph contains 25,371 methods and 44,144 calls. SCIP indexing, Java analysis, Neo4j load and snapshot export took 8.24, 4.20, 2.37 and 3.01 seconds respectively.
* [Spring PetClinic Microservices](https://github.com/spring-petclinic/spring-petclinic-microservices/tree/68549f192d730d9967c6fcde58cdcbb1ffb07e8c) supplied [24 production files](results/spring/clinic.files) across the API gateway, customers and visits. The graph contains 102 methods, 60 Java calls and [two inferred HTTP GET links](results/spring/routes.json). The four stages took 0.78, 0.61, 0.45 and 0.06 seconds. This targeted Java compilation uses the approved Spring 6.2.8 API classpath.
* Phase times exclude cloning, dependency preparation, staging and Docker startup. Graph snapshots occupy 12,609,445 and 40,094 bytes. Each snapshot is memory-mapped and keyed by the public commit. These are immutable benchmark datasets. Refresh explicitly after a selection or indexing change. Files edited elsewhere never update these graphs.
* Calls resolve to compile-time targets. The GET matcher handles the literal client and controller patterns in this example. Runtime dispatch, general Spring proxy behavior and service discovery are outside coverage.
* [Java checks](src/SpringEdit.java) apply the expected rename lines to temporary copies, compile them and exercise [bean resolution](tests/SpringBehavior.java) and [a stubbed WebClient, request mapping and repository proxy](tests/ClinicBehavior.java). No live microservices or full upstream test suites ran. A seeded differential test checks 300 Spring and 294 PetClinic lookups against Neo4j. Backend agreement alone cannot prove the source index complete.

## Benchmark protocol

The [runner](src/ResumeTrial.java) stages only selected public files. The [first Spring question](results/spring/spring-first.txt) traces two dependency-resolution paths. The [first PetClinic question](results/spring/clinic-first.txt) traces two cross-service paths. Follow-ups repeat those tasks and request a new rename analysis. The [answer key](src/SpringEdit.java) checks sorted line sets. Benchmarked prompts are read-only. The edits above test the answer key separately.

* search and fresh use source navigation. classic and batch enable separate detailed tools or a compact lookup tool. freshBatch enables the same compact tool for a fresh follow-up. The model can ignore optional tools. Count actual calls using the MCP column.
* directClassic and directBatch require discovery and use of the respective MCP tools. The batch implementation queries Neo4j on cache misses and caches individual successful commands. directSnapshot uses the same discovery prompt with the offline graph and accepts additional depth syntax. All retries count.
* prefetch and prefetchFollow supply the offline graph's line sets for explicit commands selected in advance. This tests structured requests with no model tool round trip. The benchmark supplies the translation from question to query for free. It provides all required evidence, including the new rename lookup. A general natural-language assistant would need to choose the commands.
* resume and resumeBatch continue the original search or optional batch thread. The CLI returns cumulative usage for resumed threads. The report subtracts the matching first turn, checks the thread identity and charges elapsed time for the new process. A follow-up can benefit from previously cached input and visible source output.
* memory injects a short revision and prior answer note into a new prompt. This simulates recalled context. No personal memory retrieval or storage was tested. markdown supplies the same note in HANDOFF.md and asks Codex to read it. hybrid adds optional batch MCP to the inline note. Prior answer generation and writing the note are excluded from all follow-up comparisons.
* Time covers Codex process startup through exit plus prefetch execution when applicable. File staging, compiling and index creation are separate. Total tokens are input plus output, including cached input once. Fresh input is input minus cached input. These figures cannot be converted directly to money. Model responses, server latency and provider caches vary. Two rounds, two task families and later supplemental runs give directional evidence only. Short line-number answers favor compact retrieval.

## Replay

Use the existing Java 21 installation and project libraries. The checkout directories are target/spring-public and target/clinic-public at the exact commits above. The pinned manifests are authoritative. The [dependency inventory](results/spring/deps.sha256) covers 18 [approved Maven Central artifacts](spring-deps.txt) and 12 preexisting local cache artifacts. No target below downloads dependencies. Restore missing inputs from approved sources before indexing.

```sh
make spring-report          # regenerate from recorded usage, no inference
make spring-check           # requires local Neo4j and both public copies
make spring-index           # optional rebuild of only these graph scopes and snapshots
make spring-timing          # five live and five offline measurements per project
make spring-trials          # runs missing trials with hosted Codex and regenerates report
```

For a new full run, preserve results/spring/runs under a new name, then use make spring-trials. Partial continuation requires the original target state and Codex benchmark threads. Keep the original results with the corresponding timing and index files. Raw CLI streams, working copies, thread identifiers, JARs and binary snapshots remain local under ignored target directories. The report can be regenerated without those streams.

## What changed in the measured runs

All 60 sessions matched the line-set key. The [tool audit](results/spring/audit.json) records lookup arguments, successful calls, rejected calls and handoff reads. Run `make spring-audit` while the original ignored CLI logs are available.

* Optional graph access alone did little. Codex used shell navigation in all eight optional first-question runs. Required detailed MCP used 16.1% more total tokens than search. The original batch mode rejected three depth arguments and averaged 0.9% more tokens. Offline MCP accepted the observed variants in one call per run, saving 7.9% on Spring and 28.8% on PetClinic. The backend and parser changed together, so these trials cannot isolate their individual effects.
* When commands are known, passing local results directly cut combined tokens by 70.6% across both turns. The prompt already contained the requested facts. This is best suited to repeatable, structured tasks. For an open-ended follow-up, continuing the original thread had the smallest fresh-input count among the source-only strategies and avoided re-reading a handoff.
* The inline memory proxy and Markdown handoff contained the same prior answers. The file approach used 14.2% more total tokens than fresh search despite lower uncached input. The extra tool turns carried context again. Use durable notes for decisions and outstanding work. Choose thread resume or a focused graph query for code facts.
