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
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["protobuf"] { uri = "package://sake92.github.io/deder-plugins/pkl/protobuf@0.10.0" }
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
    config {
      defaults {
        enabled = true
        protoc {
          kind = "system-path"
        }
        builtins {}
        plugins {}
        imports {
          includeProjectDependencies = true
          dependencyArtifacts {}
          paths {}
        }
        descriptor = null
        main {}
        test {}
      }
    }
  }
}
```

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `builtins { ... }` adds to the default, `builtins = new Listing { ... }` replaces it. Nested settings like `protoc` and `main` are amended the same way.

## Scala code

[ScalaPB](https://scalapb.github.io) and other generators written in Scala or Java run with the `jvm-maven` resolver.
Deder fetches them from Maven and starts them with the `java` that runs Deder:

```pkl
plugins {
  new PB.ProtobufPlugin {
    config {
      defaults {
        protoc {
          kind = "binary-maven"
          dependency = "com.google.protobuf:protoc:4.37.1"
        }
        plugins {
          new {
            name = "scala"
            options = "flat_package,scala3_sources,grpc"
            resolver {
              kind = "jvm-maven"
              dependency = "com.thesamet.scalapb::compilerplugin:0.11.22"
              mainClass = "scalapb.ScalaPbCodeGenerator"
            }
          }
        }
      }
    }
  }
}
```

The `name` is up to you, but must be unique and not one of protoc's own languages, like `java`.
Leave out `scala3_sources` in Scala 2 modules, and `grpc` if you don't need ScalaPB's own gRPC services.

These generators only make the services, so add them next to ScalaPB, which makes the message classes:

| Library | `dependency` | `mainClass` | `options` | ScalaPB |
|---|---|---|---|---|
| [fs2-grpc](https://github.com/typelevel/fs2-grpc) | `org.typelevel::fs2-grpc-codegen:3.2.0` | `fs2.grpc.codegen.Fs2CodeGenerator` | `flat_package` | `0.11.22`, with `grpc` |
| [http4s-grpc](https://github.com/http4s/http4s-grpc) | `org.http4s::http4s-grpc-generator:0.5.0` | `org.http4s.grpc.generator.Http4sGrpcCodeGenerator` | `flat_package` | `1.0.0` |
| [Pekko gRPC](https://pekko.apache.org/docs/pekko-grpc/current/) | `org.apache.pekko::pekko-grpc-codegen:2.0.0` | `org.apache.pekko.grpc.gen.Main` | `flat_package,language=Scala` | `1.0.0-alpha.6` |

- Use the ScalaPB version that the library is built with, as in the table.
- Give all generators of a module the same `flat_package` setting, or the services won't find the messages.
- Add the runtime libraries to the module's `deps`.

The [`consumer-scala` example](https://github.com/sake92/deder-plugins/tree/main/deder-protobuf/examples/consumer-scala)
has a working server and client for each of them.

The `jvm-maven` resolver does not work on Windows yet.

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-protobuf/pkl/ProtobufPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/protobuf@<version>`

## Tasks

- `protobufSourceFiles` (source files discovery)
- `protobufConfig` (a hash of the module's merged config; it exists so that a config change regenerates the code)
- `protobufGenerate` (source generator)
- `protobufGenerateResources` (resource generator)
