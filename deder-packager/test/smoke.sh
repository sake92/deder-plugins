#!/usr/bin/env bash
# End-to-end check: publishes the plugin locally, packages the consumer example and runs the unpacked launcher.
set -euo pipefail

plugin_dir="$(cd "$(dirname "$0")/.." && pwd)"
repo_dir="$(cd "$plugin_dir/.." && pwd)"
fixture="$(mktemp -d "$plugin_dir/examples/.packager-smoke.XXXXXX")"
cleanup() {
  (cd "$fixture" && deder shutdown >/dev/null 2>&1) || true
  rm -rf "$fixture"
}
trap cleanup EXIT
cp -R "$plugin_dir/examples/consumer/." "$fixture/"
sed -i.bak 's#"../../resources/PackagerPlugin.pkl"#"'"$plugin_dir"'/resources/PackagerPlugin.pkl"#' "$fixture/deder.pkl"
(cd "$repo_dir" && deder exec -t publishLocal -m deder-packager)
cd "$fixture"

deder exec --no-color -t universalZip -m app
deder exec --no-color -t universalTgz -m app
zip=.deder/out/app/universalZip/greeter-1.0.0.zip
tgz=.deder/out/app/universalTgz/greeter-1.0.0.tgz
[[ -f $zip && -f $tgz ]]

for archive in zip tgz; do
  dir="$(mktemp -d)"
  if [[ $archive == zip ]]; then unzip -q "$zip" -d "$dir"; else tar -xzf "$tgz" -C "$dir"; fi
  app="$dir/greeter-1.0.0"
  [[ -x $app/bin/greeter && -f $app/bin/greeter.bat ]]
  if command -v shellcheck >/dev/null; then shellcheck -s sh "$app/bin/greeter"; fi
  [[ -f $app/lib/app.jar && -f $app/lib/core.jar ]]
  ls "$app/lib" | grep -q '^os-lib_3-.*\.jar$'
  # a symlink to the launcher works too, e.g. one in a directory on PATH
  ln -s "$app/bin/greeter" "$dir/greeter-link"
  out="$(cd "$app" && APP_CONF=conf/app.conf "$dir/greeter-link" Deder)"
  echo "$archive: $out"
  [[ "$out" == "Hello, Deder! (from app.conf)" ]]
  out="$(cd "$app" && APP_CONF=conf/app.conf JAVA_OPTS="-Dgreeting=Howdy" bin/greeter)"
  [[ "$out" == "Howdy, world! (from app.conf)" ]]
  # launcher arguments: -D, -J, -jvm-debug, and -- before application arguments that look like them
  out="$(cd "$app" && APP_CONF=conf/app.conf bin/greeter -Dgreeting=Hey -J-Xmx256m -- -Dnot-a-property)"
  [[ "$out" == "Hey, -Dnot-a-property! (from app.conf)" ]]
  out="$(cd "$app" && APP_CONF=conf/app.conf bin/greeter -jvm-debug 0 2>&1)"
  [[ "$out" == *"Listening for transport dt_socket"* && "$out" == *"Hello, world!"* ]]
  # launcher extras: another main class, a default environment variable, -v and -h
  out="$(cd "$app" && bin/greeter-upper Deder)"
  [[ "$out" == "HELLO, DEDER! (from conf)" ]]
  out="$(cd "$app" && bin/greeter)" # APP_CONF comes from launcherEnv
  [[ "$out" == "Hello, world! (from app.conf)" ]]
  # extraClasspath: conf/ comes before the JARs, so its upper.txt wins over the one in app.jar
  unzip -p "$app/lib/app.jar" upper.txt | grep -q "from the JAR"
  sed -i.bak 's/from conf/edited after install/' "$app/conf/upper.txt"
  out="$(cd "$app" && bin/greeter-upper Deder)"
  [[ "$out" == "HELLO, DEDER! (edited after install)" ]]
  mv "$app/conf/upper.txt.bak" "$app/conf/upper.txt"
  out="$(cd "$app" && bin/greeter -v 2>&1)"
  [[ "$out" == *"Running: "*"example.run"* ]]
  (cd "$app" && bin/greeter --help) | grep -q "GREETER_OPTS"
  out="$(cd "$app" && GREETER_OPTS=-Dgreeting=Hiya bin/greeter)"
  [[ "$out" == "Hiya, world! (from app.conf)" ]]
  # application.ini lines count as the first arguments
  echo "-Dgreeting=Ahoy" >> "$app/conf/application.ini"
  out="$(cd "$app" && APP_CONF=conf/app.conf bin/greeter)"
  [[ "$out" == "Ahoy, world! (from app.conf)" ]]
  rm -rf "$dir"
done

# A bundled runtime: the app runs with no other Java reachable
sed -i.bak 's#jvmOptions = new Listing#jlink = true; jvmOptions = new Listing#' deder.pkl
sleep 3 # let the server reload deder.pkl
deder exec --no-color -t universalZip -m app
dir="$(mktemp -d)"
unzip -q "$zip" -d "$dir"
app="$dir/greeter-1.0.0"
[[ -x $app/jre/bin/java ]]
grep -q 'MODULES="java.base' "$app/jre/release"
out="$(cd "$app" && APP_CONF=conf/app.conf JAVA_HOME=/nonexistent PATH=/usr/bin:/bin bin/greeter Deder)"
echo "jlink: $out ($(du -sh "$app/jre" | cut -f1) runtime)"
[[ "$out" == "Hello, Deder! (from app.conf)" ]]
rm -rf "$dir"

# jpackage: an app image for this OS, with the jlinked runtime and both launchers
deder exec --no-color -t jpackage -m app
case "$(uname -s)" in
  Darwin) bin=.deder/out/app/jpackage/dist/greeter.app/Contents/MacOS ;;
  *) bin=.deder/out/app/jpackage/dist/greeter/bin ;;
esac
out="$(APP_CONF="$PWD/app/conf/app.conf" JAVA_HOME=/nonexistent PATH=/usr/bin:/bin "$bin/greeter" Deder)"
echo "jpackage: $out"
[[ "$out" == "Hello, Deder! (from app.conf)" ]]
out="$("$bin/greeter-upper" Deder)"
[[ "$out" == "HELLO, DEDER! (from the JAR)" ]]

# A .deb package with a systemd service (the bundled runtime is left out when not built on Linux)
deder exec --no-color -t debianPackage -m app
deb=.deder/out/app/debianPackage/greeter_1.0.0_all.deb
[[ -f $deb ]]
if docker info >/dev/null 2>&1; then
  out="$(docker run --rm -v "$PWD/$deb:/tmp/greeter.deb:ro" debian:trixie-slim sh -ec '
    dpkg-deb --info /tmp/greeter.deb | grep -q "Package: greeter"
    apt-get update -qq
    DEBIAN_FRONTEND=noninteractive apt-get install -y -qq /tmp/greeter.deb >/dev/null
    getent passwd greeter >/dev/null
    test -f /usr/lib/systemd/system/greeter.service
    test -f /etc/default/greeter
    test "$(readlink /usr/share/greeter/conf)" = /etc/greeter
    test "$(stat -c %U /var/log/greeter)" = greeter
    APP_CONF=/etc/greeter/app.conf greeter Deder
    greeter-upper Deder
    DEBIAN_FRONTEND=noninteractive apt-get purge -y -qq greeter >/dev/null
    ! getent passwd greeter >/dev/null
    ! test -e /var/log/greeter
    echo purged
  ')"
  echo "deb: $out"
  [[ "$out" == *"Hello, Deder! (from app.conf)"* && "$out" == *"HELLO, DEDER! (from conf)"* && "$out" == *purged* ]]
fi

# Container images, built without the Docker daemon; run them if Docker is available
# (the bundled runtime is left out: it is for the OS that made it)
deder exec --no-color -t dockerImageTar -m app
[[ -f .deder/out/app/dockerImageTar/image.tar ]]
if docker info >/dev/null 2>&1; then
  docker load -i .deder/out/app/dockerImageTar/image.tar
  out="$(docker run --rm greeter:1.0.0 Deder)"
  echo "docker (tar): $out"
  [[ "$out" == "Hello, Deder! (from app.conf)" ]]
  # the launcher's arguments work in the container too
  out="$(docker run --rm greeter:latest -Dgreeting=Hey)"
  [[ "$out" == "Hey, world! (from app.conf)" ]]
  docker rmi greeter:1.0.0 greeter:latest >/dev/null

  deder exec --no-color -t dockerImageBuild -m app
  out="$(docker run --rm greeter:1.0.0 Deder)"
  echo "docker (daemon): $out"
  [[ "$out" == "Hello, Deder! (from app.conf)" ]]
  docker rmi greeter:1.0.0 greeter:latest >/dev/null

  # A distroless base image has no shell: run java directly; dockerCmd gives the default arguments
  sed -i.bak 's#dockerEnv = #dockerBaseImage = "gcr.io/distroless/java21-debian12"; dockerEntrypoint = "java"; dockerCmd = new Listing { "Cmd" }; dockerEnv = #' deder.pkl
  sleep 3 # let the server reload deder.pkl
  deder exec --no-color -t dockerImageBuild -m app
  out="$(docker run --rm greeter:1.0.0)"
  echo "docker (distroless, java entrypoint with an argument file): $out"
  [[ "$out" == "Hello, Cmd! (from app.conf)" ]]
  out="$(docker run --rm greeter:1.0.0 Deder)"
  [[ "$out" == "Hello, Deder! (from app.conf)" ]]
  docker rmi greeter:1.0.0 greeter:latest >/dev/null

  # Push a multi-platform image to a throwaway local registry, then pull and run it
  registry="deder-packager-smoke-registry"
  docker run -d --rm -p 5055:5000 --name "$registry" registry:2 >/dev/null
  trap 'docker stop "$registry" >/dev/null 2>&1 || true; cleanup' EXIT
  sed -i.bak 's#dockerEnv = #dockerRepository = "localhost:5055/greeter"; dockerAllowInsecureRegistries = true; dockerPlatforms = new Listing { "linux/amd64"; "linux/arm64" }; dockerEnv = #' deder.pkl
  sleep 3 # let the server reload deder.pkl
  deder exec --no-color -t dockerImagePush -m app
  index="$(curl -s -H 'Accept: application/vnd.oci.image.index.v1+json, application/vnd.docker.distribution.manifest.list.v2+json' http://localhost:5055/v2/greeter/manifests/1.0.0)"
  [[ "$index" == *'"architecture":"amd64"'* && "$index" == *'"architecture":"arm64"'* ]]
  docker pull -q localhost:5055/greeter:1.0.0 >/dev/null
  out="$(docker run --rm localhost:5055/greeter:1.0.0 Deder)"
  echo "docker (registry, amd64 + arm64): $out"
  [[ "$out" == "Hello, Deder! (from app.conf)" ]]
  docker rmi localhost:5055/greeter:1.0.0 >/dev/null
fi
echo "Packager smoke checks passed"
