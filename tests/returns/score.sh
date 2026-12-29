#!/bin/sh
# Run only on the isolated trials. The hidden checks are outside agent packets.
set -eu
cd "$(dirname "$0")/../.."
root="$PWD/target/returns"
for trial in "$@"; do
  case "$trial" in [123]-plain|[123]-graph|[123]-recall|[123]-solo|[123]-team|[123]-memory) ;; *) exit 2;; esac
  out="$root/$trial"
  test -f "$out/result.json"
  diff -ru "$root/baseline" "$out/app" >"$out/solution.diff" || test "$?" -eq 1
  test "$(grep -c '^diff ' "$out/solution.diff")" -eq 1
  grep -q '^diff .*shop/StoreApp.java$' "$out/solution.diff"
  cp tests/returns/HistoryOracle.java ../cycle-store/checks/ReturnBoundaries.java "$out/"
  (
    cd "$out"
    mkdir -p score
    javac --release 21 -proc:none -cp 'app/lib/*' -d score app/src/main/java/shop/*.java app/src/test/java/shop/*.java ReturnBoundaries.java HistoryOracle.java
    for suite in StockTest StoreTest ReturnTest ReturnBoundaries HistoryOracle; do
      java -cp 'score:app/lib/*' "shop.$suite"
    done
  ) >"$out/score.log" 2>&1
  echo "$trial $(tail -1 "$out/score.log")"
done
