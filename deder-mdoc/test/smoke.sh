#!/usr/bin/env bash
# Publishes the plugin locally and runs it on copies of the consumer example.
set -euo pipefail

plugin_dir="$(cd "$(dirname "$0")/.." && pwd)"
repo_dir="$(cd "$plugin_dir/.." && pwd)"
fixture="$(mktemp -d "$plugin_dir/examples/.mdoc-smoke.XXXXXX")"
cleanup() {
  (cd "$fixture" && deder shutdown >/dev/null 2>&1) || true
  rm -rf "$fixture"
}
trap cleanup EXIT
(cd "$plugin_dir/examples/consumer" && cp -R deder.pkl core site docs "$fixture/")
(cd "$repo_dir" && deder exec -t publishLocal -m deder-mdoc)
cd "$fixture"

# Code fences see the module's classpath, including its moduleDeps; variables are replaced
deder exec -t mdoc -m site
site=.deder/out/site/mdoc/site
grep -q '# Greeter 1.2.3' "$site/index.md"
grep -q 'res0: String = "Hello, World!"' "$site/index.md"
grep -q 'List("Hello, Ana!", "Hello, Mirza!")' "$site/index.md"
[[ -f "$site/notes.txt" ]]

# The default output is emptied first: a deleted page does not linger
rm docs/notes.txt
deder exec -t mdoc -m site
[[ ! -f "$site/notes.txt" ]]

# mdocCheck needs a configured output
if deder exec -t mdocCheck -m site; then
  echo "mdocCheck without output unexpectedly succeeded" >&2
  exit 1
fi

# A code fence that does not compile fails the task
echo $'```scala mdoc\nGreeter.greet(42)\n```' >>docs/index.md
if deder exec -t mdoc -m site; then
  echo "A failing code fence unexpectedly succeeded" >&2
  exit 1
fi

# A README generated from a template, checked by mdocCheck; a Scala 2.13 module
cat >deder.pkl <<'EOF'
amends "https://sake92.github.io/deder/config/v0.26.0/DederProject.pkl"
import "../../resources/MdocPlugin.pkl" as Mdoc

plugins {
  new Mdoc.MdocPlugin {
    version = "0.7.1-SNAPSHOT"
    config {
      modules {
        ["legacy"] {
          enabled = true
          input = "docs/README.md"
          output = "README.md"
        }
      }
    }
  }
}

modules {
  new ScalaModule {
    id = "legacy"
    root = "core"
    scalaVersion = "2.13.16"
  }
}
EOF
# Pick up the new deder.pkl
deder shutdown >/dev/null 2>&1 || true
printf '# Readme\n\n```scala mdoc\nexample.Greeter.greet(util.Properties.versionNumberString)\n```\n' >docs/README.md
if deder exec -t mdocCheck -m legacy; then
  echo "mdocCheck unexpectedly succeeded before README.md was written" >&2
  exit 1
fi
deder exec -t mdoc -m legacy
# Compiled against the module's classpath; run on mdoc's scala-library, which may be newer
grep -q 'res0: String = "Hello, 2.13.' README.md
deder exec -t mdocCheck -m legacy
echo "Stale" >>README.md
if deder exec -t mdocCheck -m legacy; then
  echo "mdocCheck unexpectedly accepted a stale README.md" >&2
  exit 1
fi
echo "mdoc smoke checks passed"
