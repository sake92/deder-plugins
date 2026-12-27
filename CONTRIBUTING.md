






Prerequisites:

- `deder` of course
- JDK 21+



Java bindings for a plugin's Pkl config (e.g. `deder-protobuf/pkl/ProtobufPlugin.pkl`) are generated at build time
by the deder-pkl plugin, configured in the root `deder.pkl`. They are not committed: edit the `.pkl` file and build.

Run tests from the repo root:

```bash
deder exec -t test -m deder-protobuf-test
```


## Plugin defaults

Plugins should be useful as soon as they are added to `plugins { ... }`, and touch only the modules they apply to:

1. `enabled = true` by default. The plugin narrows itself with signals it can detect, e.g. `.proto` files,
   a scripts directory, `publish = true`, a configured url or spec file. Users configure only the exceptions.
2. `enabled = false` by default only when there is no such signal and enabling the plugin would add code to modules
   that did not ask for it (build-info, jmh, microbench).
3. A task that runs for all modules logs at info level and skips modules where the plugin is disabled or does not
   apply, it never fails for them. A module that is configured but incomplete, e.g. an explicit `input` that does
   not exist, fails with a clear message.
4. Tasks meant for one chosen application or benchmark module (`jmhRun`, `microbenchRun`, `springBootJar`,
   `springBootRun`) fail hard when the plugin is disabled for it: running them elsewhere is a mistake worth reporting.

## Releasing

A release publishes only the plugins that changed. The Git tag sets the version, and the default `version` in each
plugin's schema (`deder-*/pkl/*Plugin.pkl`) says which plugins are in the release: those that equal the tag.
The others keep the version of their last release.

```bash
# needs scala-cli and the pkl CLI; --dry-run only prints the plugins
scala-cli scripts/release.scala -- prepare 0.11.0
git diff  # review
git commit -am "Prepare release 0.11.0"
git push origin main

VERSION=v0.11.0 && git tag -a $VERSION -m "Release: $VERSION" && git push origin $VERSION
```

`prepare` compares each plugin with the tag of its own last release: its `src`, `resources` and `pkl` files, and its
module's config in `deder.pkl` (e.g. dependency versions). It sets the version of the changed ones, also in the docs.

- `--exclude deder-jmh` leaves out a changed plugin, e.g. when only `dederPluginApi` was bumped. The next release
  picks it up again.
- `--include deder-avro` adds a plugin. Snapshot-only plugins (default version `-SNAPSHOT`) are released only this way
  or with `--all`: then also remove them from "Snapshot-only plugins" in `docs/content/index.md`.
  Until then, only their Pkl packages are published, with every release.
- `--all` releases every plugin. Maven Central limits releases per month, and every plugin counts as one.
