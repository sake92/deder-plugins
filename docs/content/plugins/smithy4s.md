---
title: Smithy4s
description: Generate Scala code and OpenAPI specs from Smithy models with Smithy4s
pagination:
  enabled: false
layout: page.html
---

# Smithy4s

Generates Scala code from [Smithy](https://smithy.io) models with [Smithy4s](https://disneystreaming.github.io/smithy4s/), like the official sbt and Mill plugins do.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["smithy4s"] { uri = "package://sake92.github.io/deder-plugins/pkl/smithy4s@0.10.0" }
}
```

```pkl
import "@smithy4s/Smithy4sPlugin.pkl" as S4S

plugins {
  new S4S.Smithy4sPlugin {}
}

modules {
  new ScalaModule {
    id = "api"
    scalaVersion = "3.9.0"
    deps {
      "com.disneystreaming.smithy4s::smithy4s-core:0.19.14"
      // e.g. for http4s servers and clients:
      // "com.disneystreaming.smithy4s::smithy4s-http4s:0.19.14"
    }
  }
}
```

Put your `.smithy` files in the module's `smithy/` directory (`src/main/smithy/` with the Maven layout). There is nothing to run by hand: `compile` generates the code first, and generates it again only when a model, a dependency or the config changes.

The plugin doesn't add Smithy4s libraries to your module. Add `smithy4s-core`, or a library that depends on it, at the same version as `smithy4sVersion`. The plugin warns when the module has none or has a different version.

## Tasks

| Task | What it does |
|------|--------------|
| `smithy4sSourceFiles` | Lists the models (`.smithy` and `.json`) in `inputDirs`, and the `smithyBuild` file. |
| `smithy4sGenerate` | Runs the Smithy4s codegen CLI and adds the generated Scala code to the module's sources. Cached. |
| `smithy4sGenerateResources` | Adds the generated resources to the module's resources: OpenAPI specs (`<namespace>.<Service>.json`) and the Smithy library files (`META-INF/smithy/`). |
| `smithy4sConfig` | The module's merged config. It exists so that a config change regenerates the code. |

They exist for Scala, Scala.js and Scala Native modules, and their test modules. Generated files go to `.deder/out/<module>/smithy4sGenerate/`.

## How it works

- The codegen CLI (`smithy4s-codegen-cli`, version `smithy4sVersion`) runs in its own JVM. Its JARs never reach your classpath.
- Models in the module's dependencies are visible to codegen, so you can use shapes from libraries that ship Smithy specs. Smithy4s generates code only for your own namespaces. It skips the ones an upstream JAR has already generated.
- `smithyDeps` adds JARs with Smithy specs to codegen only, e.g. AWS service specs.
- With `smithyLibrary`, the models are copied into the JAR's `META-INF/smithy/`, so projects that depend on the published JAR can use your shapes.
- The wildcard type argument in generated code is `?` for Scala 3.1 and newer, and `_` for older versions, like in the sbt and Mill plugins.
- The CLI itself always resolves `alloy-core` and `smithy4s-protocol` from Maven Central.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `smithyDeps { ... }` adds to the default, `smithyDeps = new Listing { ... }` replaces it. Paths are relative to the module root.

| Field | Default | Purpose |
|-------|---------|---------|
| `enabled` | `true` | Generate code for this module. |
| `smithy4sVersion` | `"0.19.14"` | Codegen version. Keep it equal to your Smithy4s libraries' version. |
| `inputDirs` | `{}` | Directories with models. Empty means `smithy`, or `src/main/smithy` / `src/test/smithy` with the Maven layout. |
| `smithyDeps` | `{}` | Dependencies with Smithy specs used by codegen only, not added to the classpath. |
| `generateOpenApi` | `true` | Generate OpenAPI specs for services whose protocol supports them, e.g. `alloy#simpleRestJson`. |
| `smithyLibrary` | `true` | Put the models into the module's resources (`META-INF/smithy/`). |
| `smithyBuild` | `null` | A `smithy-build.json` file, e.g. for OpenAPI conversion settings. |
| `transformers` | `{}` | Names of Smithy model transformers to apply. |
| `extraArgs` | `{}` | Arguments added as is to the CLI `generate` command. |

```pkl
plugins {
  new S4S.Smithy4sPlugin {
    config {
      defaults { generateOpenApi = false }
      modules {
        ["aws-client"] {
          smithyDeps { "com.disneystreaming.smithy:aws-dynamodb-spec:2023.09.22" }
        }
      }
    }
  }
}
```

## Limitations

- Models of another module in the same build are not visible to codegen. Put shared models in one module, or publish that module and depend on its JAR.
- Smithy4s package remapping and namespace filters are set in the models, with the `smithy4sCodegen` metadata key, as described in the Smithy4s docs.
