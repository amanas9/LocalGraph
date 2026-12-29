#!/bin/sh
# Read-only replay against the saved cycle-store experiment. No model calls.
set -eu
cd "$(dirname "$0")/.."
cp='target/localgraph/*:target/localgraph/lib/*:target/service-tests'
javac --release 21 -cp "$cp" -d target/service-tests tests/ServiceMemoryProof.java
exec java -cp "$cp" ServiceMemoryProof
