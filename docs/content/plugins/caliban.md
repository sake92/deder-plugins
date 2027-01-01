---
title: Caliban
description: Generate Caliban GraphQL clients and server types from GraphQL schemas
pagination:
  enabled: false
layout: page.html
---

# Caliban

Generates Scala code from GraphQL schemas with [Caliban](https://ghostdogpr.github.io/caliban/)'s code generator, like the official sbt plugin does: type-safe clients (the default), or the Scala types of a schema for a Caliban server.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["caliban"] { uri = "package://sake92.github.io/deder-plugins/pkl/caliban@0.10.0" }
}
```

```pkl
import "@caliban/CalibanPlugin.pkl" as C

plugins {
  new C.CalibanPlugin {}
}

modules {
  new ScalaModule {
    id = "app"
    scalaVersion = "3.9.0"
    deps {
      "com.github.ghostdogpr::caliban-client:3.3.1"
    }
  }
}
```

Put your `.graphql` files in the module's `graphql/` directory (`src/main/graphql/` with the Maven layout). There is nothing to run by hand: `compile` generates the code first, and generates it again only when a schema or the config changes.

Each schema becomes a client object in package `caliban`, named after the file: `graphql/Github.graphql` becomes `caliban.Github`.

```scala
import caliban.Github.*

val query = Query.user("42")(User.id ~ User.name)
println(query.toGraphQL().query) // query{user(id:"42"){id name}}
```

The plugin doesn't add Caliban libraries to your module. Clients need `caliban-client`, server types need `caliban` (or a Caliban adapter, e.g. `caliban-quick`), at the version of `calibanVersion`. The plugin warns when one is missing or has a different version.

## Tasks

| Task | What it does |
|------|--------------|
| `calibanSourceFiles` | Lists the `.graphql` files in `inputDirs`. |
| `calibanGenerate` | Runs Caliban's code generator and adds the generated Scala code to the module's sources. Cached. |
| `calibanConfig` | A hash of the module's merged config (and the project's `.scalafmt.conf`). It exists so that a config change regenerates the code. |

They exist for Scala and Scala.js modules, and their test modules. Generated files go to `.deder/out/<module>/calibanGenerate/`.

## Server types

With `genType = "schema"`, Caliban generates the types of a schema instead of a client, for you to implement with Caliban. They go to the objects `Types` (the object and input types) and `Operations` (`Query`, `Mutation`, `Subscription`) in `packageName`:

```pkl
plugins {
  new C.CalibanPlugin {
    config {
      defaults {
        genType = "schema"
        packageName = "com.example.api"
        // Scala 3: `derives` clauses for Caliban's schema derivation
        addDerives = true
      }
    }
  }
}
```

```scala
import com.example.api.Operations.Query
import com.example.api.Types.*

val api = graphQL(RootResolver(Query(books = ZIO.succeed(List(Book("978-0", "Deder in Action"))))))
```

Since these objects have fixed names, generate server types from at most one schema per package.

## Schemas with their own settings, and URLs

`schemas` gives a schema file settings of its own, or reads a schema from a running GraphQL server with introspection. Each codegen field set in an entry replaces the module's:

```pkl
plugins {
  new C.CalibanPlugin {
    config {
      defaults {
        packageName = "com.example.gql"
        scalarMappings { ["DateTime"] = "java.time.OffsetDateTime" }
        schemas {
          // The server's own schema: types to implement, not a client
          new { file = "graphql/Api.graphql"; genType = "schema" }
          // A client for another service, from its running server
          new {
            url = "https://api.example.com/graphql"
            headers { ["Authorization"] = "Bearer \(read("env:API_TOKEN"))" }
            clientName = "ExampleApi"
          }
        }
      }
    }
  }
}
```

A schema from a URL is read again only when the config changes. To pick up a changed remote schema, run `deder clean` on the module.

## How it works

- Caliban's code generator (`caliban-codegen`, version `calibanVersion`) runs in its own JVM. Its JARs never reach your classpath.
- The generated code is formatted with scalafmt, using `.scalafmt.conf` in the project root if there is one, else Caliban's own config. The first run downloads scalafmt. Set `enableFmt = false` to skip formatting.
- A schema that doesn't parse fails the build with its path and the position of the error.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `imports { ... }` adds to the default, `imports = new Listing { ... }` replaces it. Paths are relative to the module root.

| Field | Default | Purpose |
|-------|---------|---------|
| `enabled` | `true` | Generate code for this module. |
| `calibanVersion` | `"3.3.1"` | Codegen version. Keep it equal to your Caliban libraries' version (3.x). Caliban 3.3 needs Scala 3.9 or newer on Scala 3: set e.g. `3.2.1` for an older one. |
| `inputDirs` | `{}` | Directories with schemas. Empty means `graphql`, or `src/main/graphql` / `src/test/graphql` with the Maven layout. |
| `schemas` | `{}` | Schema files with their own settings, and schemas from URLs (see above). |

The codegen fields apply to every schema. An entry in `schemas` can override each of them for its schema.

| Field | Default | Purpose |
|-------|---------|---------|
| `genType` | `"client"` | `client` for a Caliban client, `schema` for server types. |
| `packageName` | `"caliban"` | Package of the generated code. |
| `clientName` | `null` | Name of the client object and of the file. Unset means the schema's file name. |
| `scalarMappings` | `{}` | Scala types of custom scalars, e.g. `["DateTime"] = "java.time.OffsetDateTime"`. With `genType = "schema"`, a schema with `ID` needs one for it too, e.g. `["ID"] = "String"`. |
| `imports` | `{}` | Imports added to the generated code. |
| `genView` | `false` | Client: a case class and a selection for each object type. |
| `splitFiles` | `false` | Client: each type in its own file. |
| `extensibleEnums` | `false` | Client: an `__Unknown` case in enums, for values added to the schema later. |
| `excludeDeprecated` | `false` | Client: leave out deprecated fields. |
| `effect` | `null` | Server: effect type of the fields. Unset means `zio.UIO`, or `F` with `abstractEffectType`. |
| `abstractEffectType` | `false` | Server: the effect as a type parameter `F[_]`. |
| `preserveInputNames` | `false` | Server: keep input type names, without an `Input` suffix. |
| `addDerives` | `false` | Server, Scala 3: `derives` clauses for Caliban's schema derivation. |
| `envForDerives` | `null` | Server: environment type of the `derives` clauses. |
| `enableFmt` | `true` | Format the generated code with scalafmt. |
| `scalafmtPath` | `null` | scalafmt config, relative to the project root. |

Entries in `schemas` also have `file` or `url` (exactly one; a `file` can be outside of `inputDirs`, and must exist), `headers` for the introspection query, and `supportIsRepeatable` / `supportDeprecatedArgs`, which choose the fields that query asks for.

## Limitations

- Caliban's compile-time code generation (`caliban-codegen-sbt`'s `CompileTimeCalibanServerPlugin`, a client generated from a Caliban API in another module) is not supported.
