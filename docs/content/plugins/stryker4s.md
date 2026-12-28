---
title: Stryker4s
description: Mutation testing of Scala code
pagination:
  enabled: false
layout: page.html
---

# Stryker4s

Tests your tests, with [Stryker4s](https://stryker-mutator.io/docs/stryker4s/getting-started/). It makes small changes (mutants) in your code, like `>=` to `>` or `true` to `false`, and runs the tests against each one. A mutant that no test notices survives, and shows what your tests don't check. The mutation score is the percentage of detected mutants.

Your sources and your normal build don't change: mutated code is compiled into the task's own directory.

Needs a Deder version newer than 0.28.0. Until there is one, use the early-access version: put `version=early-access` in `.deder/server.properties`.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)). Use the first release after 0.9.0, which is the first one with this plugin:

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.28.0" }
  ["stryker4s"] { uri = "package://sake92.github.io/deder-plugins/pkl/stryker4s@<version>" }
}
```

```pkl
import "@stryker4s/Stryker4sPlugin.pkl" as Stryker

plugins {
  new Stryker.Stryker4sPlugin {
    config {
      defaults {
        excludedMutations { "StringLiteral" }
        thresholdBreak = 50
      }
    }
  }
}
```

Run it on a test module:

```sh
deder exec -t stryker -m core-test
```

It prints the undetected mutants and the score, and writes an HTML report to `.deder/out/core-test/stryker/report/index.html`.

```
[core-test] 17. [Survived] [EqualityOperator]
[core-test] core/src/example/Prices.scala:7:14
[core-test] -	>=
[core-test] +	>
...
Mutation score: 71.43% (15 of 21 mutants detected)
```

## Tasks

| Task | Modules | What it does |
|------|---------|--------------|
| `stryker` | Scala test | Mutates the Scala modules in the test module's `moduleDeps` and runs its tests against the mutants. Fails when the score is below `thresholdBreak`. Runs on one module at a time, and is not cached. |
| `strykerModules` | Scala, Scala test | Used by `stryker`: compiles and lists the modules it can mutate. |
| `strykerConfig` | Scala, Scala test | A hash of the module's merged config. It exists so that the tasks run again in watch mode when the config changes. |

## Configuration

Set fields in `defaults` or override them in `modules["module-id"]`. `enabled` applies to mutated modules and to test modules, the other fields to the test module that `stryker` runs on.

| Field | Default | Purpose |
|-------|---------|---------|
| `enabled` | `true` | On a main module: mutate it. On a test module: allow `stryker` to run on it. |
| `stryker4sVersion` | `"1.1.2"` | Stryker4s version. The plugin is built with the default one, a version with other internals may not work. |
| `mutateModules` | `{}` | Ids of the modules to mutate, also ones the test module depends on indirectly. Empty means its direct `moduleDeps`. |
| `mutate` | `{}` | Globs of the files to mutate, relative to the project root, e.g. `core/src/**.scala`. Ones that start with `!` exclude files. Empty means all Scala sources of the mutated modules. |
| `testFilter` | `{}` | Test classes to run, e.g. `com.example.*`. Ones that start with `!` are excluded. |
| `reporters` | `console`, `html` | Also `json` and `dashboard`. |
| `excludedMutations` | `{}` | [Kinds of mutations](https://stryker-mutator.io/docs/stryker4s/configuration/#excluded-mutations-seqstring) to leave out. |
| `thresholdHigh`, `thresholdLow` | `80`, `60` | A score below these is logged as a warning, or as an error. |
| `thresholdBreak` | `0` | Fail below this score. Must be lower than `thresholdLow`. |
| `timeoutMillis`, `timeoutFactor` | `5000`, `1.5` | A mutant counts as detected when its tests take longer than `timeoutFactor` × their normal time + `timeoutMillis`. |
| `concurrency` | CPU cores / 4 + 1 | Number of test JVMs that run in parallel. |

In `defaults`, `reporters { "json" }` adds to the default reporters and `reporters = new { "json" }` replaces them. In `modules`, lists always replace the ones in `defaults` and need `= new Listing { ... }`.

Stryker4s' [other settings](https://stryker-mutator.io/docs/stryker4s/configuration/) can be set in a `stryker4s.conf` in the project root, which wins over the fields above for all modules. Arguments win over both:

```sh
deder exec -t stryker -m core-test -- --concurrency 2 --mutate '**/Prices.scala'
```

`base-dir`, `files`, `static-tmp-dir`, `clean-tmp-dir`, `legacy-test-runner` and `test-runner` have no effect.

To ignore mutations in a piece of code, annotate it with `@SuppressWarnings(Array("stryker4s.mutation.StringLiteral"))`.

## How it works

- All mutants are compiled at once, behind a switch, and the test JVMs turn them on one by one. So the code is compiled once, not once per mutant.
- A mutant that doesn't compile is left out, and the module is compiled a second time.
- Each mutant runs only the test classes that cover it. A mutant that no test covers counts as undetected.
- Test JVMs use the test module's `jvmOptions`, `forkEnv` and `javaHome`. Stryker4s starts them with `-Xmx4G`; an `-Xmx` in `jvmOptions` replaces it.
- Deder compiles the mutated code, with the module's `scalacOptions`, without the ones for warnings and syntax. Generated and Java sources are not mutated.
- The mutated sources stay in `.deder/out/<module>/stryker/mutated/` until the next run.

## Limitations

- JVM only: Scala.js and Scala Native modules are not supported.
- Scala 3 modules need Scala 3.9 or newer, because Stryker4s 1.1 is built with it. Scala 2.12 and 2.13 work.
- The mutated modules must have the same Scala binary version as the test module.
- Code that runs only once, like a `val` in an `object`, can't be tested. Its mutants are ignored.
- Modules that the test module reaches only through a Java module can't be mutated.
