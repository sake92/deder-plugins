---
title: japicmp
description: Report API changes since a published version
pagination:
  enabled: false
layout: page.html
---

# japicmp

Compares the API of a module with a published version and writes reports of everything that changed, using [japicmp](https://siom79.github.io/japicmp/). It can also fail the build for incompatible changes. Works for Java and Scala JVM modules. For Scala APIs, the [MiMa](mima.html) plugin is usually the better check: japicmp sees only the bytecode.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.28.0" }
  ["japicmp"] { uri = "package://sake92.github.io/deder-plugins/pkl/japicmp@0.9.1-SNAPSHOT" }
}
```

```pkl
import "@japicmp/JapicmpPlugin.pkl" as J

plugins {
  new J.JapicmpPlugin {
    config {
      defaults {
        oldVersion = "1.0.0"
        excludes { "com.example.internal"; "com.example.*.internal" }
      }
    }
  }
}
```

- `deder exec -t japicmp` compares the modules and fails for the changes you [forbid](#fail-the-build).
- `deder exec -t japicmpReport -m <module-id>` writes one report for a module and all the modules it depends on. It never fails because of changes.

Only modules with `publish = true` are compared, with the coordinates of their `pomSettings`.

## Reports

`japicmp` writes `japicmp.html`, `japicmp.md`, `japicmp.xml` and `japicmp.diff` (text) to `.deder/out/<module-id>/japicmpCompare/reports/`.

`japicmpReport` writes `api-report.html` and `api-report.diff` to `.deder/out/<module-id>/japicmpReport/`. Each is a single file that you can publish. For a report of the whole project, run it for a module that depends on all the published ones. That module does not have to be published itself:

```pkl
new JavaModule {
  id = "api-report"
  root = "api-report"
  moduleDeps { core; client }
}
```

## Choose the versions

The current code is compared with `oldVersion`. Arguments override the config for all modules, e.g. in CI:

```bash
# current code and 1.0.0
deder exec -t japicmp -- --old-version 1.0.0

# two published versions
deder exec -t japicmpReport -m api-report -- --old-version 1.0.0 --new-version 1.1.0
```

To compare with other artifacts, e.g. for a drop-in replacement of another library, list them in `oldArtifacts`. They are compared together, as if they were one JAR:

```pkl
modules {
  ["parquet-compat"] {
    oldArtifacts { "org.apache.parquet:parquet-column:1.17.0"; "org.apache.parquet:parquet-hadoop:1.17.0" }
    includes { "org.apache.parquet.schema.MessageType"; "org.apache.parquet.hadoop.ParquetReader" }
  }
}
```

`oldVersion` and `--old-version` do not apply to such a module, and it does not have to be published.

## Fail the build

Nothing fails by default. These options make the `japicmp` task fail, after it writes the reports:

- `failOnBinaryIncompatibility`: compiled code that uses the old version would not run with the new one.
- `failOnSourceIncompatibility`: source code that uses the old version would not compile with the new one.
- `failOnSemverIncompatibility`: the changes need a bigger version change by [Semantic Versioning](https://semver.org). Never fails for 0.x versions.

## Missing classes

japicmp needs the superclasses and interfaces of the compared classes. Optional and provided dependencies of a published version are not downloaded. If a class of theirs is missing, the task fails and names it: set `ignoreMissingClasses = true` to continue without it.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `excludes { ... }` adds to the default, `excludes = new Listing { ... }` replaces it.

| Field | Default | Purpose |
|---|---|---|
| `enabled` | `true` | Enable the comparison. |
| `japicmpVersion` | `"1.1.0"` | japicmp version. It runs in its own JVM. |
| `oldVersion` | none | Published version to compare with. |
| `newVersion` | none | Published version to use instead of the current code. |
| `oldArtifacts` | empty | Artifacts to compare with, instead of `oldVersion`. |
| `includes` | empty | Compare only these packages, classes, members or `@annotations`. |
| `excludes` | empty | Leave these out. A package includes its subpackages. |
| `accessModifier` | `"protected"` | Lowest access level to compare: `"public"`, `"protected"`, `"package"` or `"private"`. |
| `onlyModified` | `true` | Report only what changed. |
| `ignoreMissingClasses` | `false` | Continue when a superclass or interface is not found. |
| `failOnBinaryIncompatibility` | `false` | See [Fail the build](#fail-the-build). |
| `failOnSourceIncompatibility` | `false` | See [Fail the build](#fail-the-build). |
| `failOnSemverIncompatibility` | `false` | See [Fail the build](#fail-the-build). |

`includes` and `excludes` use [japicmp's syntax](https://siom79.github.io/japicmp/CliTool.html), with `*` as a wildcard: `com.example`, `com.example.Api`, `com.example.Api#method(int)`, `@com.example.Internal`.

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-japicmp/pkl/JapicmpPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/japicmp@<version>`
