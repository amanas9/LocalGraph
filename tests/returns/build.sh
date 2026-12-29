#!/bin/sh
set -eu
mkdir -p target/returns/classes
sed 's/"codex","exec","--ephemeral"/"codex","exec","-m","gpt-6.3-astra","--ephemeral"/' workspace/CodexAgent.java > target/returns/CodexAgent.java
javac --release 21 -cp 'target/localgraph/lib/*' -d target/returns/classes target/returns/CodexAgent.java $(find workspace -name '*.java' ! -name 'CodexAgent.java') tests/returns/ReturnsBench.java
