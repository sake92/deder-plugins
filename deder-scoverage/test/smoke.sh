#!/usr/bin/env bash
# End-to-end check: publishes the plugin locally, then measures coverage in a copy of the consumer example.
set -euo pipefail

plugin_dir="$(cd "$(dirname "$0")/.." && pwd)"
repo_dir="$(cd "$plugin_dir/.." && pwd)"
fixture="$(mktemp -d "$plugin_dir/examples/.scoverage-smoke.XXXXXX")"
cleanup() {
  (cd "$fixture" && deder shutdown >/dev/null 2>&1) || true
  rm -rf "$fixture"
}
trap cleanup EXIT
cp -R "$plugin_dir/examples/consumer/." "$fixture/"
sed -i.bak 's#"../../resources/ScoveragePlugin.pkl"#"'"$plugin_dir"'/resources/ScoveragePlugin.pkl"#' "$fixture/deder.pkl"
(cd "$repo_dir" && deder exec -t publishLocal -m deder-scoverage)
cd "$fixture"

# Scala 3: 2 of 3 branches of grade, describe, but not unused
report="$(deder exec --no-color -t scoverageReport -m core-test)"
echo "$report"
[[ "$report" == *"Statement coverage:"* ]]
[[ -f .deder/out/core-test/scoverageReport/html/index.html ]]
[[ -f .deder/out/core-test/scoverageReport/xml/scoverage.xml ]]
[[ -f .deder/out/core-test/scoverageReport/cobertura/cobertura.xml ]]
grep -q 'method="unused"' .deder/out/core-test/scoverageReport/xml/scoverage.xml

# The normal compile output is never instrumented, the plugin's own output is
grades=example/Grades\$.class
! grep -q "scala/runtime/coverage/Invoker" ".deder/out/core/compile/classes/$grades"
grep -q "scala/runtime/coverage/Invoker" ".deder/out/core/scoverageCompile/classes/$grades"
deder exec --no-color -t test -m core-test

# Scala 2, through the scoverage compiler plugin
report="$(deder exec --no-color -t scoverageReport -m legacy-test)"
echo "$report"
[[ "$report" == *"Statement coverage:"* ]]

# A minimum above the measured coverage fails the report
sed -i.bak 's/minimumStatementCoverage = 50/minimumStatementCoverage = 99/' deder.pkl
# Right after the edit the server reloads deder.pkl and replaces the plugin; a report running meanwhile must still
# read its resources from the plugin's JAR
racing="$(deder exec --no-color -t scoverageReport -m core-test 2>&1 || true)"
[[ "$racing" == *"coverage"* && "$racing" != *"is null"* ]]
sleep 3
if failed="$(deder exec --no-color -t scoverageReport -m core-test 2>&1)"; then
  echo "Coverage below the minimum unexpectedly passed" >&2
  exit 1
fi
[[ "$failed" == *"Statement coverage 73.33% is below the minimum 99.00%"* ]]
echo "Scoverage smoke checks passed"
