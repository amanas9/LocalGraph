#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
root=target/returns
out=results/returns
order='1-solo 1-team 1-memory 2-team 2-memory 2-solo 3-memory 3-solo 3-team'
if [ "${1:-}" = single ]; then
  out=results/returns-single
  order='1-plain 1-graph 1-recall 2-graph 2-recall 2-plain 3-recall 3-plain 3-graph'
fi
mkdir -p "$out/patches"
javac --release 21 -cp 'target/returns/classes:target/localgraph/lib/*' -d "$root/classes" tests/returns/Structure.java tests/returns/Collect.java
java -cp "$root/classes" Structure "$root/baseline" >"$root/baseline/metrics.csv"
mv "$root/baseline/metrics.csv" "$root/baseline.csv"
for trial in $order; do
  test -f "$root/$trial/result.json" || continue
  if [ ! -f "$root/$trial/score.log" ]; then sh tests/returns/score.sh "$trial"; fi
  java -cp "$root/classes" Structure "$root/$trial/app" >"$root/$trial/metrics.csv"
  sed -e '1d' -e '2s@.*@--- a/src/main/java/shop/StoreApp.java@' -e '3s@.*@+++ b/src/main/java/shop/StoreApp.java@' "$root/$trial/solution.diff" >"$out/patches/$trial.diff"
done
java -cp "$root/classes:target/localgraph/lib/*" Collect "$out" $order
if [ "$(wc -l < "$out/trials.csv")" -eq 10 ]; then
  javac --release 21 -d "$root/classes" tests/returns/Report.java
  java -cp "$root/classes" Report "$@"
fi
if [ "${1:-}" = single ] && [ "$(wc -l < "$out/trials.csv")" -eq 10 ]; then
  javac --release 21 -cp "$root/classes:target/localgraph/lib/*" -d "$root/classes" tests/returns/SingleProof.java
  java -cp "$root/classes:target/localgraph/lib/*" SingleProof
fi
