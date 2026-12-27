#!/usr/bin/env bash
# End-to-end check of the plugins with cached tasks: build, change an input, build, change the plugin config, build.
# Unit tests cannot see a task that misses one of its inputs and returns an old result from the cache.
#
# It publishes the plugins locally, then runs one small project per plugin, all at the same time.
# Usage: scripts/e2e.sh [plugin...], e.g. scripts/e2e.sh protobuf pkl
# shellcheck disable=SC2329 # the check_ functions are called by name
set -euo pipefail

repo="$(cd "$(dirname "$0")/.." && pwd)"
all=(avro pkl play protobuf scoverage sourcegen spring-boot)
plugins=("$@")
[[ $# -gt 0 ]] || plugins=("${all[@]}")

# ---- helpers, run in the directory of a project

fail() {
  echo "FAILED: $1"
  if [[ -f build.log ]]; then tail -n 40 build.log; fi
  exit 1
}

# write_config <plugin> <schema file> <plugin class> <config> <modules>
write_config() {
  cat > PklProject <<EOF
amends "pkl:Project"
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.28.0" }
  ["$1"] = import("$repo/deder-$1/pkl/PklProject")
}
EOF
  cat > deder.pkl <<EOF
amends "@deder/DederProject.pkl"
import "@$1/$2" as P
plugins { new P.$3 { version = "$version"; config { defaults { $4 } } } }
modules { $5 }
EOF
}

build() { deder exec --no-color "$@" > build.log 2>&1 < /dev/null || fail "deder exec $*"; }

# has <text> <file or directory>
has() { grep -rqF -- "$1" "$2" || fail "expected '$1' in $2"; }
has_not() { if grep -rqF -- "$1" "$2"; then fail "unexpected '$1' in $2"; fi; }

# cached <task output directory> <deder arguments...>: the same build again must not run the task
cached() {
  local metadata="$1/metadata.json"
  shift
  [[ -f $metadata ]] || fail "no $metadata"
  sleep 1
  touch before-build
  build "$@"
  if [[ $metadata -nt before-build ]]; then fail "not cached: deder exec $*"; fi
}

# ---- one check per plugin

check_avro() {
  local modules='new ScalaModule { id = "m"; root = "."; scalaVersion = "3.9.0" }'
  local out=.deder/out/m/avroGenerate
  mkdir avro
  echo '{"type":"record","name":"A","namespace":"x","fields":[{"name":"one","type":{"type":"array","items":"int"}}]}' > avro/A.avsc
  write_config avro AvroPlugin.pkl AvroPlugin '' "$modules"
  build -t avroGenerate
  has 'one: Seq[Int]' "$out/sources"
  cached "$out" -t avroGenerate
  sed -i.bak 's/"one"/"two"/' avro/A.avsc
  build -t avroGenerate
  has 'two: Seq[Int]' "$out/sources"
  write_config avro AvroPlugin.pkl AvroPlugin 'types { arrayType = "ScalaVector" }' "$modules"
  build -t avroGenerate
  has 'two: Vector[Int]' "$out/sources"
}

check_pkl() {
  local modules='new JavaModule { id = "m"; root = "." }'
  local out=.deder/out/m/pklJavaCodegen
  local sources='sourceModules { "conf/*.pkl" }'
  mkdir conf
  printf 'module x.App\none: String\n' > conf/App.pkl
  write_config pkl PklPlugin.pkl PklPlugin "enabled = true; javaCodegen { $sources }" "$modules"
  build -t pklJavaCodegen
  has 'String one' "$out/sources"
  has_not 'getOne()' "$out/sources"
  cached "$out" -t pklJavaCodegen
  echo 'two: String' >> conf/App.pkl
  build -t pklJavaCodegen
  has 'String two' "$out/sources"
  write_config pkl PklPlugin.pkl PklPlugin "enabled = true; javaCodegen { $sources; generateGetters = true }" "$modules"
  build -t pklJavaCodegen
  has 'getOne()' "$out/sources"
}

check_play() {
  local modules='new ScalaModule { id = "m"; root = "."; scalaVersion = "3.9.0"; sources = new { "app" }; resources = new { "conf" } }'
  local out=.deder/out/m/playRoutes
  mkdir app conf
  echo 'GET /one controllers.Home.one()' > conf/routes
  write_config play PlayPlugin.pkl PlayPlugin '' "$modules"
  build -t playRoutes
  has 'controllers.Home.one' "$out/sources"
  cached "$out" -t playRoutes
  echo 'GET /two controllers.Home.two()' >> conf/routes
  build -t playRoutes
  has 'controllers.Home.two' "$out/sources"
  has 'class ReverseHome' "$out/sources"
  write_config play PlayPlugin.pkl PlayPlugin 'reverseRouter = false; jsReverseRouter = false' "$modules"
  build -t playRoutes
  has_not 'class ReverseHome' "$out/sources"
}

check_protobuf() {
  local modules='new JavaModule { id = "m"; root = "." }'
  local protoc='protoc { kind = "binary-maven"; dependency = "com.google.protobuf:protoc:4.36.2" }'
  local out=.deder/out/m/protobufGenerate
  local descriptor=.deder/out/m/protobufGenerateResources/resources/app.desc
  mkdir protobuf
  printf 'syntax = "proto3";\npackage x;\nmessage One { string a = 1; }\n' > protobuf/app.proto
  write_config protobuf ProtobufPlugin.pkl ProtobufPlugin "$protoc; descriptor { fileName = \"app.desc\" }" "$modules"
  build -t protobufGenerateResources
  has One "$descriptor"
  cached "$out" -t protobufGenerateResources
  # nothing but the descriptor is generated, so the generated sources stay the same
  echo 'message Two { string b = 1; }' >> protobuf/app.proto
  build -t protobufGenerateResources
  has Two "$descriptor"
  write_config protobuf ProtobufPlugin.pkl ProtobufPlugin "$protoc; builtins { new { name = \"java\" } }" "$modules"
  build -t protobufGenerateResources
  has 'class App' "$out/sources"
  [[ ! -e $descriptor ]] || fail "the descriptor is still in the resources"
}

check_scoverage() {
  local core='local const c = new ScalaModule { id = "c"; root = "c"; scalaVersion = "3.9.0" }'
  local modules='c; new ScalaTestModule { id = "t"; root = "t"; scalaVersion = "3.9.0"; moduleDeps { c }; deps { "org.scalameta::munit:1.3.7" } }'
  mkdir -p c/src t/src
  printf 'package a\nobject A { def f(x: Int) = if x > 0 then 1 else 2 }\n' > c/src/A.scala
  printf 'package b\nobject B { def g = 3 }\n' > c/src/B.scala
  echo 'class T extends munit.FunSuite { test("f") { assertEquals(a.A.f(1), 1) } }' > t/src/T.scala
  statements() { grep -o 'Statement coverage: [^ ]* ([0-9/]*)' build.log | head -n 1; }
  write_config scoverage ScoveragePlugin.pkl ScoveragePlugin '' "$modules"
  echo "$core" >> deder.pkl
  build -t scoverageReport -m t
  local everything without_b
  everything="$(statements)"
  build -t scoverageReport -m t
  cached .deder/out/c/scoverageCompile -t scoverageReport -m t
  write_config scoverage ScoveragePlugin.pkl ScoveragePlugin 'excludedPackages { "b.*" }' "$modules"
  echo "$core" >> deder.pkl
  build -t scoverageReport -m t
  without_b="$(statements)"
  [[ -n $everything && -n $without_b && $everything != "$without_b" ]] ||
    fail "excludedPackages did not change the coverage: '$everything', '$without_b'"
  echo 'object A2 { def h = 4 }' >> c/src/A.scala
  build -t scoverageReport -m t
  [[ $(statements) != "$without_b" ]] || fail "a new class did not change the coverage: $without_b"
}

check_sourcegen() {
  local modules='new ScalaModule { id = "m"; root = "."; scalaVersion = "3.9.0" }'
  local out=.deder/out/m/sourcegenGenerate
  mkdir -p deder/sourcegen
  # copies its config into a generated source
  script() {
    cat > "deder/sourcegen/$1.scala" <<EOF
@main def gen$1(configPath: String): Unit =
  val config = java.nio.file.Path.of(configPath)
  val text = java.nio.file.Files.readString(config).replaceAll("[^a-z0-9-]+", " ")
  java.nio.file.Files.writeString(config.getParent.resolve("sources/$1.scala"), s"// \$text\nobject $1 { val v = $2 }\n")
EOF
  }
  script One 1
  script Two 2
  write_config sourcegen SourcegenPlugin.pkl SourcegenPlugin '' "$modules"
  build -t compile
  cached "$out" -t compile
  script One 11
  build -t compile
  has 'val v = 11' "$out/sources/One.scala"
  rm deder/sourcegen/Two.scala
  build -t compile
  [[ ! -e "$out/sources/Two.scala" ]] || fail "the source of a deleted script is still there"
  write_config sourcegen SourcegenPlugin.pkl SourcegenPlugin 'extra { ["key"] = "changed-value" }' "$modules"
  build -t compile
  has changed-value "$out/sources/One.scala"
}

check_spring-boot() {
  local modules='new JavaModule { id = "m"; root = "." }'
  local out=.deder/out/m/springBootJar
  start_class() { unzip -p "$out/m-spring-boot.jar" META-INF/MANIFEST.MF | tr -d '\r' | grep '^Start-Class: '; }
  mkdir -p src/x
  for name in One Two; do
    echo "package x; public class $name { public static void main(String[] args) {} }" > "src/x/$name.java"
  done
  write_config spring-boot SpringBootPlugin.pkl SpringBootPlugin 'mainClass = "x.One"' "$modules"
  build -t springBootJar
  [[ $(start_class) == 'Start-Class: x.One' ]] || fail "wrong $(start_class)"
  cached "$out" -t springBootJar
  echo 'package x; class Three {}' > src/x/Three.java
  build -t springBootJar
  # not grep -q: it would stop reading early, and unzip then fails with pipefail
  unzip -l "$out/m-spring-boot.jar" | grep 'x/Three.class' > /dev/null || fail "a new class is not in the jar"
  write_config spring-boot SpringBootPlugin.pkl SpringBootPlugin 'mainClass = "x.Two"' "$modules"
  build -t springBootJar
  [[ $(start_class) == 'Start-Class: x.Two' ]] || fail "wrong $(start_class) after changing mainClass"
}

# ---- run them

for plugin in "${plugins[@]}"; do
  [[ " ${all[*]} " == *" $plugin "* ]] || { echo "No check for '$plugin', only for: ${all[*]}" >&2; exit 2; }
done

cd "$repo"
echo "Publishing locally: ${plugins[*]}"
modules=()
for plugin in "${plugins[@]}"; do modules+=(-m "deder-$plugin"); done
if ! published="$(deder exec --no-color -t publishLocal "${modules[@]}" 2>&1)"; then
  echo "$published"
  exit 1
fi
version="$(deder exec --no-color -t version -m "deder-${plugins[0]}" 2> /dev/null |
  sed -nE 's/^[[:space:]]+([0-9]+\.[0-9]+\.[0-9]+(-SNAPSHOT)?)$/\1/p' | head -n 1)"
[[ -n $version ]] || { echo "Could not read the version of the plugins" >&2; exit 1; }

work="$(mktemp -d)"
cleanup() {
  for project in "$work"/*/; do (cd "$project" && deder shutdown > /dev/null 2>&1 < /dev/null) || true; done
  rm -rf "$work"
}
trap cleanup EXIT

pids=()
for plugin in "${plugins[@]}"; do
  mkdir "$work/$plugin"
  (cd "$work/$plugin" && "check_$plugin" > check.log 2>&1) &
  pids+=($!)
done
failed=0
for i in "${!plugins[@]}"; do
  if wait "${pids[$i]}"; then
    echo "OK      ${plugins[$i]}"
  else
    failed=1
    echo "FAILED  ${plugins[$i]}"
    sed 's/^/        /' "$work/${plugins[$i]}/check.log"
  fi
done
exit $failed
