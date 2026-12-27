---
title: Protobuf
description: Protobuf plugin tasks and schema
pagination:
  enabled: false
layout: page.html
---

# Protobuf

Generates protobuf and gRPC Java/Scala code from `.proto` files.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.28.0" }
  ["protobuf"] { uri = "package://sake92.github.io/deder-plugins/pkl/protobuf@0.9.0" }
}
```

Add it to your plugins list:
```pkl
import "@protobuf/ProtobufPlugin.pkl" as PB

plugins {
  new PB.ProtobufPlugin {}
}
```

Here are the defaults if you need to tweak them:
```pkl
plugins {
  new PB.ProtobufPlugin {
    config = new PB.ProtobufPluginConfig {
      defaults = new PB.ModuleDefaults {
        enabled = true
        protoc = new PB.ResolverConfig {
          kind = "system-path"
        }
        builtins = new {}
        plugins = new {}
        imports = new PB.ImportConfig {
          includeProjectDependencies = true
          dependencyArtifacts = new {}
          paths = new {}
        }
        descriptor = null
        main = new PB.SourceSetConfig {}
        test = new PB.SourceSetConfig {}
      }
      modules = new Mapping {}
    }
  }
}
```

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-protobuf/pkl/ProtobufPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/protobuf@<version>`

## Tasks

- `protobufSourceFiles` (source files discovery)
- `protobufConfig` (a hash of the module's merged config; it exists so that a config change regenerates the code)
- `protobufGenerate` (source generator)
- `protobufGenerateResources` (resource generator)
