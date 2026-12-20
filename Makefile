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
