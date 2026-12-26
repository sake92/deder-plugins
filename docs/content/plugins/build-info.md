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
    config = new BI.BuildInfoPluginConfig {
      modules = new Mapping {
        ["my-module"] = new BI.ModuleOverride {
          enabled = true
          extra = new Mapping {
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
    config = new BI.BuildInfoPluginConfig {
      defaults = new BI.ModuleDefaults {
        enabled = false
        packageName = null
        objectName = "BuildInfo"
        includeGitHash = false
        includeTimestamp = false
        extra = new Mapping {}
      }
      modules = new Mapping {}
    }
  }
}
```

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-build-info/pkl/BuildInfoPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/build-info@<version>`

## Tasks

- `buildInfoGenerate` (source generator)
