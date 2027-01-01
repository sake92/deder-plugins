---
title: Scoverage
description: Measure statement and branch coverage of Scala code
pagination:
  enabled: false
layout: page.html
---

# Scoverage

Measures statement and branch coverage of Scala modules with [scoverage](https://github.com/scoverage), and writes HTML, scoverage XML and Cobertura XML reports.

Your normal build is never instrumented. The plugin compiles the Scala sources a second time, with instrumentation, into its own directory. Then it runs your tests with those classes placed before the normal ones on the classpath. `compile`, `test`, `jar` and `publish` don't change, and you don't need to switch coverage on or off.

Needs Deder 0.29.0 or newer.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["scoverage"] { uri = "package://sake92.github.io/deder-plugins/pkl/scoverage@0.10.0" }
}
```

```pkl
import "@scoverage/ScoveragePlugin.pkl" as Scoverage

plugins {
  new Scoverage.ScoveragePlugin {
    config {
      defaults {
        excludedPackages { "com\\.example\\.generated\\..*" }
        minimumStatementCoverage = 80
      }
    }
  }
}
```

Run it on a test module:

```sh
deder exec -t scoverageReport -m core-test
```

This compiles the modules `core-test` depends on with instrumentation, runs its tests against them and writes the reports into `.deder/out/core-test/scoverageReport/` (`html/index.html`, `xml/scoverage.xml`, `cobertura/cobertura.xml`). It prints the statement and branch coverage. The report covers every Scala module the test module depends on, transitively. Arguments after `--` select tests like they do for `test`, e.g. `deder exec -t scoverageReport -m core-test -- example.%`.

## Tasks

| Task | Modules | What it does |
|------|---------|--------------|
| `scoverageConfig` | Scala, Scala test | The config that changes the instrumented classes. It exists so that a config change recompiles them. |
| `scoverageReportConfig` | Scala test | The configured minimums. It exists so that the report is made again in watch mode when they change. |
| `scoverageCompile` | Scala, Scala test | Compiles a Scala module's sources with instrumentation into `.deder/out/<module>/scoverageCompile/`. On a test module it compiles nothing and collects the instrumented modules it depends on. Cached. |
| `scoverageTest` | Scala test | Runs the tests with the instrumented classes before the normal ones, like `test` (forked JVMs, `forkEnv`, `testParallelism`, JUnit XML). Fails when a test fails. |
| `scoverageReport` | Scala test | Runs `scoverageTest`, then writes the reports. Fails when coverage is below a configured minimum. |

## How it works

- **Scala 3** has coverage built into the compiler (`-coverage-out`) and its standard library, so nothing extra is downloaded.
- **Scala 2** uses the scoverage compiler plugin and runtime, version `scoverageVersion`.
- The instrumented compile uses the module's `scalacOptions`, compiler plugins and compile classpath, plus its normal classes directory. Generated sources and Java sources are not instrumented: their classes come from the normal compile.
- It is not incremental: a source change recompiles the whole module with instrumentation.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `excludedFiles { ... }` adds to the default, `excludedFiles = new Listing { ... }` replaces it. `enabled`, `scoverageVersion` and the excludes apply to the instrumented (main) modules, the minimums to the test module whose report is checked.

| Field | Default | Purpose |
|-------|---------|---------|
| `enabled` | `true` | Instrument this module. A disabled module is still compiled normally and its tests still run. |
| `scoverageVersion` | `"2.5.3"` | Scoverage compiler plugin and runtime version, for Scala 2 only. |
| `excludedPackages` | `{}` | Regexes of fully qualified class, object and package names not to instrument. |
| `excludedFiles` | `{}` | Regexes of source file paths not to instrument. |
| `minimumStatementCoverage` | `0` | Fail `scoverageReport` below this statement coverage, in percent. |
| `minimumBranchCoverage` | `0` | Fail `scoverageReport` below this branch coverage, in percent. |

## Limitations

- JVM only: Scala.js and Scala Native modules are not supported.
- Two test modules that cover the same module share its measurement data, so run their reports one at a time.
- Coverage is collected through modules that have the task (Scala modules). A Java module between a test module and a Scala module stops the chain.
