






Prerequisites:

- `deder` of course
- JDK 21+
- `pkl-codegen-java`



Pkl bindings should be regenerated after editing a plugin's Pkl config (e.g. `deder-protobuf/resources/ProtobufPlugin.pkl`):

```bash
Run `./scripts/gen-plugin-bindings.sh deder-build-info` to generate java bindings
```

Bindings are committed in this repository.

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
