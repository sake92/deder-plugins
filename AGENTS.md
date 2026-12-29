# AGENTS.md

## Build System

This project uses [Deder](https://sake92.github.io/deder/) as its build tool, configured via Pkl files (`deder.pkl`). JDK 21+ is required.

### Common commands (run from repo root)

```bash
# Compile / test all modules
deder exec -t compile
deder exec -t test

# Compile / test a specific plugin module
deder exec -t compile -m deder-protobuf
deder exec -t test -m deder-protobuf-test

# Same for other plugins
deder exec -t test -m deder-build-info-test

# Publish a plugin locally (for local consumer testing)
deder exec -t publishLocal -m deder-protobuf
```

### Running a single test

munit supports filtering by name. Pass extra args to the test task:

```bash
deder exec -t test -m deder-protobuf-test -- -F "test name substring"
```

### End-to-end checks

`scala-cli scripts/e2e.scala` publishes the plugins locally and builds a small project per plugin several times, with
changed inputs and plugin config in between. It finds cached tasks that miss an input, which unit tests cannot see.
Run only some plugins with `scala-cli scripts/e2e.scala -- protobuf pkl`. For a plugin with a cached task, add a check
to `checks` there. CI runs it too.

### Pkl bindings

Each plugin's Java bindings (the classes for its `pkl/*Plugin.pkl` schema, plus their Pkl class mappings) are generated at build time by the deder-pkl plugin, configured in the root `deder.pkl`. Nothing to regenerate or commit: edit the `.pkl` file and build.
The root build runs a *published* deder-pkl, pinned by `version` in the root `deder.pkl`; bump it only to a version that is already published.

## Architecture

The repo contains three Deder plugins, each in its own subdirectory:

| Directory | Plugin ID | Description |
|---|---|---|
| `deder-protobuf/` | `protobuf` | Protobuf / gRPC code generation via `protoc` |
| `deder-build-info/` | `build-info` | Generates a Scala object, a Java class or a `.properties` file with build metadata |
| `deder-spring-boot/` | `spring-boot` | Bundles (JarLauncher layout) and runs Spring Boot 3.x apps |
| `deder-pkl/` | `pkl` | Generates Java classes from Pkl modules with `pkl-codegen-java` |
| `deder-packager/` | `packager` | Zip and tar.gz packages with launcher scripts |
| `deder-jacoco/` | `jacoco` | Java and Scala coverage with the JaCoCo agent |
| `deder-scoverage/` | `scoverage` | Scala statement and branch coverage with scoverage |
| `deder-header/` | `header` | Creates and checks license headers in source files |
| `deder-java-format/` | `java-format` | Formats Java sources with google-java-format or palantir-java-format, in a forked JVM |
| `deder-mdoc/` | `mdoc` | Typechecked Markdown docs with mdoc |
| `deder-smithy4s/` | `smithy4s` | Scala code and OpenAPI specs from Smithy models with the Smithy4s codegen CLI |
| `deder-japicmp/` | `japicmp` | API change reports against published versions, with the japicmp CLI in a forked JVM |
| `deder-missinglink/` | `missinglink` | Finds calls to classes and methods missing from the runtime classpath |
| `deder-twirl/` | `twirl` | Compiles Twirl templates to Scala code, with the Twirl compiler in an isolated classloader |
| `deder-play/` | `play` | Play Framework apps: compiles routes files, with the routes compiler in an isolated classloader, and serves `public/` assets |
| `deder-caliban/` | `caliban` | Caliban GraphQL clients and server types, with caliban-codegen in a forked JVM |
| `deder-avro/` | `avro` | Scala case classes from Avro schemas, with avrohugger in a forked JVM |
| `deder-stryker4s/` | `stryker4s` | Mutation testing of Scala code, with Stryker4s in a forked JVM |

Each plugin follows the same structure:
- `pkl/*Plugin.pkl` — the Pkl schema users import in their `deder.pkl` (`import "@<name>/<Name>Plugin.pkl"`), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/<name>@<version>`. `pkl/PklProject` amends the shared `PluginPklProject.pkl` (which depends on the Deder config package, `@deder/DederPlugins.pkl`); commit `pkl/PklProject.deps.json` (`pkl project resolve`), code generation needs it. The release workflow publishes the packages of the released plugins (see Releasing in `CONTRIBUTING.md`): zips on the GitHub release, metadata committed to `docs/static/pkl/` (GitHub Pages). A published package never changes.
- `src/ba/sake/deder/<plugin>/` — Scala 3 implementation; the entry point is `*PluginImpl extends ba.sake.deder.plugin.DederPlugin`, registered in `resources/META-INF/services/ba.sake.deder.plugin.DederPlugin`
- `test/` — munit `FunSuite` tests
- `examples/consumer/` — minimal project consuming the published plugin

The web and TUI dashboards and the Tooling Protocol client now live in the [Deder repo](https://github.com/sake92/deder).

### Plugin lifecycle

Each plugin's `*PluginImpl.init(ctx: PluginContext)`:
1. Evaluates the Pkl config via `ctx.evaluateConfig(classOf[...])` using the generated Java bindings (tests use `PluginConfigEvaluator.evaluate(PluginSchema.file, ...)`, with the schema file in `pkl/`)
2. Returns `PluginSetup(tasks)` with its tasks (wired together with `.dependsOn(...)`, built-in tasks from `ctx.coreTasks`)
3. Returns `Left(errorMessage)` on config errors

Tasks are built with `TaskBuilder[T](name)` plus `withX` options, finished with `build` or `buildCached` (needs a `dependsOn`).
Generators use `TaskBuilder.sourceGenerator` / `resourceGenerator`, file inputs `TaskBuilder.sourceFiles`.
Every task that reads the plugin config must depend on a `TaskBuilder.configValue` task (named `<plugin>Config`), so
`--watch` and cached tasks see config changes. Return a hash when the config can hold secrets.
Use only the `ba.sake.deder.plugin` API: the server's other classes and libraries are not visible to plugins at runtime,
so declare every library a plugin uses (e.g. coursier in deder-protobuf) in its own `deps`.
See https://sake92.github.io/deder/howtos/plugins.html.

**Reuse Deder instead of reimplementing it.** Compiling, finding and running tests, resolving dependencies, classpaths:
Deder already does these, so use `ctx.coreTasks` and the `TaskContext` methods (`compile`, `runTests`,
`fetchDependencies`...). If the plugin API doesn't offer what a plugin needs, don't write a second implementation in the
plugin: first expose a new task or method in the plugin API, in the [Deder repo](https://github.com/sake92/deder)
(`plugin-api/`, see its `AGENTS.md`), then use it from the plugin.

### Config normalisation pattern

`defaults` and the entries of `modules` are the same `ModuleConfig` class, and Pkl merges them (`modules: Mapping<String, ModuleConfig> = new { default = (_) -> defaults }`). Each plugin's `*ConfigNormalizer` or `*Settings` takes the module's entry, or `defaults` if it has none, and converts it to Scala types. Test it with Pkl text, not with the generated Java classes: those skip the merging.
Declare optional listings, mappings and objects as `x: Listing<String>?`, without `= null`: with it, users cannot write `x { ... }`.
In docs, write `modules { ["module-id"] { ... } }`: with `= new ...` for `modules` or an entry, `defaults` is lost.

## Development Workflow

Always use `.worktrees/` git worktrees for development. Create an isolated worktree before starting any feature work:

```bash
# Example: create a worktree for feature work
git worktree add .worktrees/<feature-name> main
```

**Exception:** Only work directly on `main` if explicitly told to by the user.

## What Not to Commit

Do not commit AI agent session artifacts. These are working files for AI tools and must stay out of version control:

- `docs/superpowers/` — Superpowers skill/plan files
- Any session-scoped plan or spec files dropped by AI agents (e.g. `plan.md`, `spec.md` in repo subdirectories)

These paths are already covered by `.gitignore`; do not add exceptions.

## Key Conventions

- **Scala 3**, scalafmt with `runner.dialect = scala3`, `maxColumn = 120`
- Keep Scala on the 3.9.0 LTS version for future updates.
- **munit** (`org.scalameta::munit`) for all tests; test classes extend `munit.FunSuite`
- The root `deder.pkl` uses `CreateScalaModules` helpers to define both the main module and the test module (named `<id>-test`) for each plugin
- `defaults` + `modules` pattern: `defaults` applies to all modules; a module's entry in `modules` starts from it and changes only what it sets
- `supportedModuleTypes` in each task restricts which Deder module types (Java, Scala, their test variants) the task activates for
- if `examples/consumer/` projects reference the plugin via a local `SNAPSHOT` version; use `publishLocal` before running them
