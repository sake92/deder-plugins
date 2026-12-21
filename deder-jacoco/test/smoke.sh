#!/usr/bin/env bash
# End-to-end check: publishes the plugin locally, then measures coverage in a copy of the consumer example.
set -euo pipefail

plugin_dir="$(cd "$(dirname "$0")/.." && pwd)"
repo_dir="$(cd "$plugin_dir/.." && pwd)"
fixture="$(mktemp -d "$plugin_dir/examples/.jacoco-smoke.XXXXXX")"
cleanup() {
  (cd "$fixture" && deder shutdown >/dev/null 2>&1) || true
  rm -rf "$fixture"
}
trap cleanup EXIT
cp -R "$plugin_dir/examples/consumer/." "$fixture/"
sed -i.bak 's#"../../resources/JacocoPlugin.pkl"#"'"$plugin_dir"'/resources/JacocoPlugin.pkl"#' "$fixture/deder.pkl"
(cd "$repo_dir" && deder exec -t publishLocal -m deder-jacoco)
cd "$fixture"

# Java, tested with JUnit 5: abs is covered, twice is not
report="$(deder exec --no-color -t jacocoReport -m calc-test)"
echo "$report"
[[ "$report" == *"Line coverage:"* ]]
out=.deder/out/calc-test/jacocoReport
[[ -f $out/html/index.html && -f $out/xml/jacoco.xml && -f $out/csv/jacoco.csv ]]
grep -q 'name="twice"' $out/xml/jacoco.xml
grep -q 'example,Calc,' $out/csv/jacoco.csv
# test classes are not reported
! grep -q 'CalcTest' $out/csv/jacoco.csv

# Scala, tested with munit
report="$(deder exec --no-color -t jacocoReport -m core-test)"
echo "$report"
[[ "$report" == *"Line coverage:"* ]]
grep -q 'example,Grades' .deder/out/core-test/jacocoReport/csv/jacoco.csv

# The normal test task is unaffected
deder exec --no-color -t test -m calc-test

# A minimum above the measured coverage fails the report
sed -i.bak 's/minimumLineCoverage = 30/minimumLineCoverage = 99/' deder.pkl
sleep 3
if failed="$(deder exec --no-color -t jacocoReport -m calc-test 2>&1)"; then
  echo "Coverage below the minimum unexpectedly passed" >&2
  exit 1
fi
[[ "$failed" == *"Line coverage"*"is below the minimum 99.00%"* ]]
echo "JaCoCo smoke checks passed"
