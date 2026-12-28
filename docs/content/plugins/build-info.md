---
title: Build Info
description: Build Info plugin tasks and schema
pagination:
  enabled: false
layout: page.html
---

# Build Info

Generates a Scala `BuildInfo` object with build metadata constants.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.28.0" }
  ["build-info"] { uri = "package://sake92.github.io/deder-plugins/pkl/build-info@0.9.0" }
}
```

The plugin is off by default, because it adds a generated source to each module it runs for. Enable it in the modules that need it:
```pkl
import "@build-info/BuildInfoPlugin.pkl" as BI

plugins {
  new BI.BuildInfoPlugin {
    config {
      modules {
        ["my-module"] {
          enabled = true
          extra {
            ["appName"] = "my-service"
            ["buildProfile"] = "dev"
          }
        }
      }
    }
  }
}
```

Here are the defaults if you need to tweak them:
```pkl
plugins {
  new BI.BuildInfoPlugin {
    config {
      defaults {
        enabled = false
        packageName = null
        objectName = "BuildInfo"
        includeGitHash = false
        includeTimestamp = false
        extra {}
      }
    }
  }
}
```

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `extra { ... }` adds to the default, `extra = new Mapping { ... }` replaces it.

## Generated code

Scala modules get a `BuildInfo` object, Java modules a `BuildInfo` class with static fields, both with a `toMap`:

| Field | Value |
|---|---|
| `moduleName` | the module id |
| `moduleVersion` | the version of the module's `pomSettings`, or `0.1.0-SNAPSHOT` for a module without them |
| `scalaVersion` | Scala modules only |
| `javaVersion` | version of the Java that runs Deder |
| `gitHead` | commit hash, with `includeGitHash = true` |
| `builtAtMillis` | build time, with `includeTimestamp = true` |
| each key of `extra` | its value |

A key of `extra` that is not a plain name, like `build-number`, is in backticks in Scala. In Java it is only in `toMap()`.

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-build-info/pkl/BuildInfoPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/build-info@<version>`

## Tasks

- `buildInfoGenerate` (source generator)
- `buildInfoConfig`: a hash of the module's merged config; it exists so that `buildInfoGenerate` runs again in watch mode when the config changes
