---
title: Pkl
description: Pkl plugin tasks and schema
pagination:
  enabled: false
layout: page.html
---

# Pkl

Generates Java classes from [Pkl](https://pkl-lang.org) modules with
[`pkl-codegen-java`](https://pkl-lang.org/main/current/java-binding/codegen.html), at build time.
The generated classes and their Pkl class mappings are added to the module's sources and resources,
so there is nothing to regenerate by hand or commit.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["pkl"] { uri = "package://sake92.github.io/deder-plugins/pkl/pkl@0.10.0" }
}
```

The plugin is off by default. Enable it and list the Pkl modules to generate classes for:
```pkl
import "@pkl/PklPlugin.pkl" as PklP

plugins {
  new PklP.PklPlugin {
    config {
      defaults {
        enabled = true
        javaCodegen {
          sourceModules { "resources/*.pkl" }
        }
      }
    }
  }
}
```

`sourceModules` are glob patterns relative to the module root. Like `pkl-codegen-java` itself, the plugin
generates classes only for these modules, not for the modules they import, so include imported local modules too.

Evaluate a config into the generated classes with the Pkl Java mapper.
The generated code needs `org.pkl-lang:pkl-config-java` and, with the default `nonNullAnnotation`,
`org.jspecify:jspecify` on the module's classpath:
```scala
val evaluator = ConfigEvaluator.preconfigured()
val config = evaluator.evaluate(ModuleSource.modulePath("/AppConfig.pkl")).as(classOf[AppConfig])
```

A module's entry starts from `defaults` and changes only what it sets. `sourceModules { ... }` adds to the default, `sourceModules = new Listing { ... }` replaces it:
```pkl
modules {
  ["my-module"] {
    javaCodegen {
      generateGetters = true
      sourceModules = new Listing { "conf/*.pkl" }
    }
  }
}
```

Here are the defaults if you need to tweak them:
```pkl
plugins {
  new PklP.PklPlugin {
    config {
      defaults {
        enabled = false
        pklVersion = null // the Deder server's Pkl version
        javaCodegen {
          sourceModules {}
          nonNullAnnotation = "org.jspecify.annotations.NonNull"
          paramsAnnotation = null // Pkl's default, org.pkl.config.java.mapper.Named
          generateGetters = false
          generateJavadoc = false
          implementSerializable = false
          addGeneratedAnnotation = false
          renames {} // e.g. ["org.example."] = "com.example.config."
          jvmArgs {}
        }
      }
    }
  }
}
```

## How it works

- `pkl-codegen-java` runs in its own JVM, at `pklVersion`, fetched from the project's repositories.
  It defaults to the Pkl version of the Deder server, which is the `pkl-config-java` version plugins compile against.
- Output is deterministic: the timestamp comment in the generated `.properties` files is removed,
  and files are rewritten only when their content changes, so unchanged classes are not recompiled.
- The task runs again when its config, a source module, a `.pkl` file next to one, or a local file they import or read
  changes, and when the Pkl project or its local dependencies change.
  Changes to remote imports (`https://...`) and to files outside of the Deder project are not tracked.
- Source modules in a [Pkl project](https://sake92.github.io/deder/reference/pkl-project.html) (a directory with a
  `PklProject`, e.g. a plugin schema that imports `@deder/DederPlugins.pkl`) are generated within it: commit its
  `PklProject.deps.json` (`pkl project resolve`). All source modules of a module must be in the same project.
  Packages are cached in `pkl/` of Deder's global cache directory, shared with the Deder server.

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-pkl/pkl/PklPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/pkl@<version>`

## Tasks

- `pklSourceFiles` (source files): the Pkl modules the generator reads
- `pklConfig`: the module's merged config; it exists so that a config change regenerates the classes
- `pklJavaCodegen` (source generator): the generated Java classes
- `pklJavaCodegenResources` (resource generator): the Pkl class mappings for those classes
