JAVA_HOME := $(shell /usr/libexec/java_home -v 21)
export JAVA_HOME
export PATH := $(JAVA_HOME)/bin:$(PATH)
CP := target/classes:lib/*
build:
	@mkdir -p target/classes
	javac --release 21 -cp 'lib/*' -d target/classes src/*.java
baseline: build
	java -cp '$(CP)' Bench baseline
verify: build
	javac --release 21 -d target/classes tests/Branch.java
	java -ea -cp target/classes branch.Branch
	java -cp '$(CP)' Verify
graph: build
	java -cp '$(CP)' Bench graph
codex-check: build
	java -cp '$(CP)' Client
report: build
	java -cp '$(CP)' Report
benchmark: build
	javac --release 21 -d target/classes tests/Branch.java
	java -ea -cp target/classes branch.Branch
	java -cp '$(CP)' Bench baseline
	java -cp '$(CP)' Verify
	java -cp '$(CP)' Bench graph
	java -cp '$(CP)' Report
.PHONY: build baseline verify graph codex-check report benchmark
gson-index: build
	java -cp '$(CP)' GsonIndex
gson-baseline: build
	java -cp '$(CP)' GsonTrial baseline 1 3
gson-graph: build
	java -cp '$(CP)' GsonTrial graph 1 3
gson-report: build
	java -cp '$(CP)' GsonReport
gson-check: build
	java -cp '$(CP)' Client gson
.PHONY: gson-index gson-baseline gson-graph gson-report gson-check
.PHONY: gson-audit
gson-audit: build
	java -cp '$(CP)' GsonAudit
.PHONY: compare compare-check
compare-check: build
	java -cp '$(CP)' BatchTest
compare: compare-check
	java -cp '$(CP)' Compare
	java -cp '$(CP)' CompareReport
.PHONY: compare-report
compare-report: build
	java -cp '$(CP)' CompareReport

.PHONY: lucene-index lucene-check lucene-trials lucene-report lucene-codex
lucene-index: build
	java -cp '$(CP)' Lucene
	java -Xmx3g -cp '$(CP)' LuceneOracle "$$(cat target/lucene-source.path)"
	java -Xmx3g -cp '$(CP)' LuceneIndex "$$(cat target/lucene-source.path)"
	java -cp '$(CP)' ModuleQueries
lucene-check: build
	java -cp '$(CP)' ModuleQueries
lucene-trials: lucene-check
	java -cp '$(CP)' LuceneTrials
	java -cp '$(CP)' LuceneReport
lucene-report: build
	java -cp '$(CP)' LuceneReport
lucene-codex: build
	java -cp '$(CP)' Client lucene

.PHONY: spring-index spring-check spring-timing spring-trials spring-report ask resume
spring-index: build
	shasum -a 256 -c results/spring/deps.sha256
	java -cp '$(CP)' SpringSources build
	java -Xmx3g -cp 'target/classes:target/spring-deps/*:lib/*' SpringIndex spring
	java -Xmx3g -cp 'target/classes:target/spring-deps/*:lib/*' SpringIndex clinic
	java -Xmx2g -cp '$(CP)' SnapshotExport
spring-check: build
	java -cp '$(CP)' SpringEdit
	java -cp '$(CP)' SpringCheck
	java -cp '$(CP)' SpringParity
spring-timing: build
	java -cp '$(CP)' SpringTiming
	java -cp '$(CP)' SpringTiming offline
spring-trials: spring-check
	java -cp '$(CP)' ResumeSuite
	java -cp '$(CP)' ResumeReport
spring-report: build
	java -cp '$(CP)' ResumeReport
SITE ?= spring
export SITE Q
ask:
	@java -Dgraph.details=true -cp '$(CP)' SpringLocal "$$SITE" "$$Q"
resume:
	@java -Dgraph.details=true -cp '$(CP)' SpringLocal "$$SITE" resume
.PHONY: context spring-audit
context:
	@java -cp '$(CP)' SpringContext "$$SITE" "$$Q"
spring-audit: build
	java -cp '$(CP)' SpringAudit

.PHONY: service service-test
service:
	@mkdir -p target/localgraph/lib target/service-classes
	@cd target/localgraph/lib && jar xf ../../../lib/scip-java.jar scip-plugin.jar
	@cp lib/jackson-*.jar target/localgraph/lib/
	javac --release 21 -cp 'target/localgraph/lib/*' -d target/service-classes workspace/*.java
	@printf 'Main-Class: LocalGraph\nClass-Path: lib/scip-plugin.jar lib/jackson-annotations-2.18.0.jar lib/jackson-core-2.18.0.jar lib/jackson-databind-2.18.0.jar\n' >target/service.mf
	jar cfm target/localgraph/localgraph.jar target/service.mf -C target/service-classes .
SERVICE_CP := target/localgraph/*:target/localgraph/lib/*:target/service-tests
service-test: service
	javac --release 21 -cp '$(SERVICE_CP)' -d target/service-tests tests/Service*.java
	java -cp '$(SERVICE_CP)' ServiceCheck
	java -cp '$(SERVICE_CP)' ServiceTeamCheck
	java -cp "$(SERVICE_CP)" ServiceRunCheck
.PHONY: service-scale service-trials
service-scale: service-test
	java -Xmx3g -cp '$(SERVICE_CP)' ServiceScale
service-trials: service-test
	java -cp '$(SERVICE_CP)' ServiceTrials

.PHONY: service-package
service-package: service-test
	@mkdir -p target/localgraph/demo
	@cp fixture/*.java target/localgraph/demo/
	@cp SERVICE.md target/localgraph/README.md
	@cp TEAM.md target/localgraph/TEAM.md
	@mkdir -p target/trial-kit/trial/src/main/java/example target/trial-kit/trial/src/test/java/example
	@cp fixture/Api.java fixture/Audit.java fixture/Worker.java fixture/Store.java fixture/Service.java target/trial-kit/trial/src/main/java/example/
	@cp tests/runner/Acceptance.java target/trial-kit/trial/src/test/java/example/
	@cp tests/runner/plan.json tests/runner/test.sh tests/runner/StoreOrderCheck.java target/trial-kit/trial/
	@cd target/localgraph && jar xf ../../lib/scip-java.jar META-INF/LICENSE && cp META-INF/LICENSE SCIP-LICENSE.txt
	@cd target/localgraph && jar --create --file ../LocalGraph-Java21.zip --no-manifest README.md TEAM.md SCIP-LICENSE.txt localgraph.jar demo/*.java -C ../trial-kit trial -C . lib/scip-plugin.jar lib/jackson-annotations-2.18.0.jar lib/jackson-core-2.18.0.jar lib/jackson-databind-2.18.0.jar
	@cd target && shasum -a 256 LocalGraph-Java21.zip >LocalGraph-Java21.zip.sha256
	@check=$$(mktemp -d "$$PWD/target/package-test.XXXXXX") && cd "$$check" && jar xf ../LocalGraph-Java21.zip && java -Dlocalgraph.state=cache -jar localgraph.jar init demo --src . && java -Dlocalgraph.state=cache -jar localgraph.jar ask demo 'Who calls Service.validate?' | grep 'Worker.retry'
.PHONY: service-report
service-report: service
	javac --release 21 -cp '$(SERVICE_CP)' -d target/service-tests tests/ServiceReport.java
	java -cp '$(SERVICE_CP)' ServiceReport

EDIT_CP := target/localgraph/*:target/localgraph/lib/*:target/edit-classes:lib/jtokkit.jar
.PHONY: edit-build edit-check edit-report edit-trials
edit-build: service
	@mkdir -p target/edit-classes
	javac --release 21 -cp '$(EDIT_CP)' -d target/edit-classes tests/edits/Edits.java tests/edits/Slices.java tests/edits/EditServer.java tests/edits/EditChecks.java tests/edits/EditReport.java
edit-check: edit-build
	shasum -a 256 -c results/spring/deps.sha256
	java -cp '$(EDIT_CP)' EditChecks replay
edit-report: edit-build
	java -cp '$(EDIT_CP)' EditReport
edit-trials: edit-build
	shasum -a 256 -c results/spring/deps.sha256
	java -cp '$(EDIT_CP)' Edits
	java -cp '$(EDIT_CP)' EditChecks
	java -cp '$(EDIT_CP)' EditReport
