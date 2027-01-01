#!/usr/bin/env bash
# End-to-end check: publishes the plugin locally, then runs mutation testing in a copy of the consumer example.
set -euo pipefail

plugin_dir="$(cd "$(dirname "$0")/.." && pwd)"
repo_dir="$(cd "$plugin_dir/.." && pwd)"
fixture="$(mktemp -d "$plugin_dir/examples/.stryker4s-smoke.XXXXXX")"
cleanup() {
  (cd "$fixture" && deder shutdown >/dev/null 2>&1) || true
  rm -rf "$fixture"
}
trap cleanup EXIT
(cd "$plugin_dir/examples/consumer" && cp -R PklProject deder.pkl app app-test core core-test legacy legacy-test "$fixture/")
(cd "$repo_dir" && deder exec -t publishLocal -m deder-stryker4s)
cd "$fixture"
# To test with a local Deder build, set e.g. DEDER_SERVER_PROPERTIES="localPath=/path/to/server.jar"
if [[ -n "${DEDER_SERVER_PROPERTIES:-}" ]]; then
  mkdir -p .deder
  echo "$DEDER_SERVER_PROPERTIES" > .deder/server.properties
fi

expect() {
  if [[ "$1" != *"$2"* ]]; then
    echo "$1"
    echo "Expected: $2" >&2
    exit 1
  fi
}
run() { deder exec --no-color -t stryker "$@" 2>&1; }
# prints the output of a run that fails
stryker() {
  local out
  out="$(run "$@")" || { echo "$out" >&2; return 1; }
  echo "$out"
}

# Scala 3: one mutant doesn't compile, one survives, those of `label` are not covered
out="$(stryker -m core-test)"
expect "$out" "1 mutant(s) gave a compiler error"
expect "$out" "Mutation score: 71.43% (15 of 21 mutants detected)"
[[ -f .deder/out/core-test/stryker/report/index.html ]]
[[ -f .deder/out/core-test/stryker/report/report.json ]]

# Two mutated modules, one of them an indirect dependency
out="$(stryker -m app-test)"
expect "$out" "Found 3 file(s) to be mutated"

# Scala 2
out="$(stryker -m legacy-test)"
expect "$out" "Mutation score: 100.00% (2 of 2 mutants detected)"

# stryker4s.conf and arguments are used, and a score below the minimum fails
echo 'stryker4s { mutate = ["!**/Basket.scala"] }' > stryker4s.conf
if out="$(run -m core-test -- --thresholds.break 90 --thresholds.low 95 --thresholds.high 99)"; then
  echo "A mutation score below the minimum unexpectedly passed" >&2
  exit 1
fi
expect "$out" "Found 1 file(s) to be mutated"
expect "$out" "is below the minimum 90%"

# The project itself is not changed
[[ ! -e target ]]
echo "Stryker4s smoke checks passed"
