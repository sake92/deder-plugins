---
title: MiMa
description: Check binary compatibility against previous releases
pagination:
  enabled: false
layout: page.html
---

# MiMa

Checks binary compatibility of Java and Scala modules (JVM, Scala.js, Scala Native) against previously published versions, using [MiMa](https://github.com/lightbend-labs/mima). Test modules are not supported.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["mima"] { uri = "package://sake92.github.io/deder-plugins/pkl/mima@0.10.0" }
}
```

```pkl
import "@mima/MimaPlugin.pkl" as MiMa

plugins {
  new MiMa.MimaPlugin {
    config {
      defaults {
        previousVersions { "1.0.0"; "1.1.0" }
        binaryIssueFilters {
          new MiMa.ProblemFilter { problem = "Problem"; name = "com.example.internal.*" }
        }
      }
    }
  }
}
```

Run `deder exec -t mimaReportBinaryIssues` for all modules, or add `-m <module-id>`. The task fails when it finds problems and prints a `ProblemFilter` you can paste into the config for each one. Modules with `publish = false` and modules without previous versions are skipped, so set `previousVersions` in `defaults` and replace it (`previousVersions = new Listing { ... }`) only for modules published after that version.

## Previous artifacts

By default, the coordinates come from the module's `pomSettings`: its `groupId`, its `artifactId` with the Scala/platform suffix (e.g. `mylib_3`), and each entry of `previousVersions`. They are resolved from the project's repositories, without transitive dependencies.

If the coordinates changed (e.g. after a rename), list them explicitly in `previousArtifacts`, e.g. `"com.example::old-name:0.9.0"`. When `previousArtifacts` is non-empty, `previousVersions` is ignored.

## Filters

A `ProblemFilter` excludes problems of a given type whose name matches a glob:

```pkl
new MiMa.ProblemFilter { problem = "DirectMissingMethodProblem"; name = "com.example.Api.oldMethod" }
```

`problem` is the simple class name of a [MiMa problem](https://github.com/lightbend-labs/mima/blob/main/core/src/main/scala/com/typesafe/tools/mima/core/Problems.scala), or `"Problem"` to match all types. Unknown types fail plugin initialization.

`backwardIssueFilters` and `forwardIssueFilters` are keyed by version: a filter applies when checking against that version or an older one, the same as in sbt-mima. Use them for breaks you accepted in a past release:

```pkl
backwardIssueFilters {
  ["1.1.0"] { new MiMa.ProblemFilter { problem = "MissingClassProblem"; name = "com.example.Legacy" } }
}
```

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `previousVersions { ... }` adds to the default, `previousVersions = new Listing { ... }` replaces it.

| Field | Default | Purpose |
|---|---|---|
| `enabled` | `true` | Enable the check. |
| `previousVersions` | empty | Versions to compare against, using `pomSettings` coordinates. |
| `previousArtifacts` | empty | Explicit coordinates; overrides `previousVersions` when set. |
| `checkDirection` | `"backward"` | `"backward"`, `"forward"` or `"both"`. |
| `binaryIssueFilters` | empty | Filters for all versions and directions. |
| `backwardIssueFilters` | empty | Backward-only filters, keyed by version. |
| `forwardIssueFilters` | empty | Forward-only filters, keyed by version. |
| `excludeAnnotations` | empty | Fully qualified annotations; annotated classes and members are skipped. |
| `reportSignatureProblems` | `false` | Report generic signature changes (`IncompatibleSignatureProblem`). |

MiMa core 1.2.1 is bundled and runs in-process.

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-mima/pkl/MimaPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/mima@<version>`
