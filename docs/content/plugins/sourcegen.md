---
title: Sourcegen
description: Sourcegen plugin tasks and schema
pagination:
  enabled: false
layout: page.html
---

# Sourcegen

Generates source code before module compilation using user-written Scala scripts.

Place scripts in `<module-root>/deder/sourcegen/` with a `@main` entry point. Scripts are compiled and executed independently — they don't require the module to compile first. Each `@main` runs in its own JVM, in the project root, and what it prints is shown in the build's output. A script that throws or exits with another code than 0 fails the build.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["sourcegen"] { uri = "package://sake92.github.io/deder-plugins/pkl/sourcegen@0.10.0" }
}
```

Add it to your plugins list:
```pkl
import "@sourcegen/SourcegenPlugin.pkl" as SG

plugins {
  new SG.SourcegenPlugin {
    config {
      defaults {
        deps {
          "com.lihaoyi::upickle:4.4.3"
          "com.lihaoyi::os-lib:0.11.10"
        }
        extra {
          ["package"] = "com.example.generated"
        }
      }
    }
  }
}
```

Here are the defaults if you need to tweak them:
```pkl
plugins {
  new SG.SourcegenPlugin {
    config {
      defaults {
        enabled = true
        deps {}
        scriptsDir = "deder/sourcegen"
        scalaVersion = null
        outputSourceSet = "main"
        extra {}
      }
    }
  }
}
```

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `deps { ... }` adds to the default, `deps = new Listing { ... }` replaces it.

## Script API

Each script is a `.scala` file with a `@main` entry point. The plugin writes a JSON config file and passes its path as the only argument:

```scala
// core/deder/sourcegen/GenerateCodecs.scala
@main def generate(configPath: String): Unit =
  val config = ujson.read(os.read(os.Path(configPath)))
  val outDir = os.Path(config("outDir").str)
  val pkg = config("config")("package").str

  val source =
    s"""package $pkg
       |
       |case class GeneratedMessage(text: String)
       |""".stripMargin

  os.write(outDir / "GeneratedMessage.scala", source)
```

### Config JSON shape

```json
{
  "outDir": "/path/to/target/deder/sourcegen/main",
  "module": {
    "id": "core",
    "root": "/home/user/project/core",
    "scalaVersion": "3.7.4",
    "moduleType": "scala"
  },
  "config": {
    "package": "com.example.generated"
  }
}
```

The `config` object mirrors the user's `extra` mapping from the Pkl config.

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-sourcegen/pkl/SourcegenPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/sourcegen@<version>`

## Tasks

- `sourcegenDiscoverScripts` — discovers `.scala` files in the scripts directory
- `sourcegenConfig` — a hash of the module's merged config; it exists so that a config change runs the scripts again
- `sourcegenGenerate` (source generator) — compiles and runs scripts, writes generated sources
