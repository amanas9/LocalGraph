#!/bin/sh
# A fresh JVM for each command. This test never writes to an existing ticket ledger.
set -eu
cd "$(dirname "$0")/.."
jar=target/localgraph/localgraph.jar
if [ ! -f "$jar" ]; then make service; fi
tmp=$(mktemp -d "$PWD/target/memory-check.XXXXXX")
mkdir "$tmp/demo"
cp fixture/*.java "$tmp/demo/"
run_memory_check() {
    java -Dlocalgraph.state="$tmp/state" -jar "$jar" task "$tmp/demo" "$@"
}
java -Dlocalgraph.state="$tmp/state" -jar "$jar" init "$tmp/demo" --src .
run_memory_check create '{"goal":"Check validation","acceptance":"Document callers","symbol":"Service.validate"}' >/dev/null
run_memory_check claim '{"id":"T1","step":"impact","actor":"alice"}' >/dev/null
marker="handoff-$(basename "$tmp")"
run_memory_check note "{\"id\":\"T1\",\"step\":\"impact\",\"actor\":\"alice\",\"text\":\"$marker\"}" >/dev/null
echo "Saved unique note: $marker"
run_memory_check resume '{"id":"T1"}' >"$tmp/resume.json"
grep -Fq "$marker" "$tmp/resume.json"
grep -Fq '"impact" : "alice"' "$tmp/resume.json"
echo 'PASS fresh process recovered the note and active owner'
run_memory_check finish '{"id":"T1","step":"impact","actor":"alice","text":"Api.submit and Worker.retry call Service.validate"}' >/dev/null
run_memory_check create '{"goal":"Check blank IDs","acceptance":"Cover both callers","symbol":"Service.validate"}' >/dev/null
run_memory_check context '{"id":"T2","step":"testplan"}' >"$tmp/context.json"
grep -Fq "$marker" "$tmp/context.json"
grep -Fq '"ticket" : "T1"' "$tmp/context.json"
echo 'PASS new ticket T2 retrieved T1 memory for the same symbol'
echo "Isolated test evidence: $tmp"
