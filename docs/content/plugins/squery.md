---
title: Squery
description: Generate Squery models and DAOs from a JDBC database
pagination:
  enabled: false
layout: page.html
---

# Squery

Generate Scala row models and DAOs from a JDBC database before compilation.

Add the plugin to `deder.pkl`:

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["squery"] { uri = "package://sake92.github.io/deder-plugins/pkl/squery@0.10.0" }
}
```

```pkl
import "@squery/SqueryPlugin.pkl" as SQ

plugins {
  new SQ.SqueryPlugin {
    config {
      defaults {
        jdbcUrl = "jdbc:h2:./database"
        jdbcDeps { "com.h2database:h2:2.6.260" }
        schemaMappings { ["PUBLIC"] = "example.db" }
      }
    }
  }
}
```

Add `ba.sake::squery:0.13.0` and the JDBC driver to the consuming Scala
module's dependencies. Run `deder exec -t squeryGenerate -m <module-id>`, or
compile the module to generate sources automatically.

## Configuration

`defaults` applies to each Scala module. Set fields in `modules { ["module-id"] { ... } }`
for one module: its entry starts from `defaults` and changes only what it sets.
`jdbcDeps { ... }` adds to the default, `jdbcDeps = new Listing { ... }` replaces it. Modules without a `jdbcUrl` are skipped. Set
`enabled = false` to skip generation explicitly.

| Field | Default | Purpose |
|---|---|---|
| `jdbcUrl` | `""` | JDBC connection URL; modules without one are skipped. |
| `jdbcDeps` | empty | Maven dependencies for the JDBC driver. |
| `schemaMappings` | empty | Database schema to Scala package mappings; required when enabled. |
| `colNameIdentifierMapper` | `"camelcase"` | Column identifier mapper (`camelcase` or `noop`). |
| `typeNameMapper` | `"camelcase"` | Type name mapper (`camelcase` or `noop`). |
| `rowTypeSuffix` | `"Row"` | Generated row type suffix. |
| `daoTypeSuffix` | `"Dao"` | Generated DAO type suffix. |
| `typeMappingRules` | empty | Ordered `column-regex\|declared-type-regex\|Scala-type` rules. |
| `includeTables` | all tables | Regexes matching `schema.table`; ordered and repeatable. |
| `excludeTables` | empty | Regexes to exclude; exclusions take precedence. |
| `newtypes` | `"none"` | Key types: `"none"` for primitives or `"iron"` for Iron newtypes. |
| `squeryVersion` | `"0.13.0"` | Squery CLI version. |

With `newtypes = "iron"`, the consuming module requires Scala 3.9.0 or newer
and `ba.sake::squery-iron:0.13.0` alongside Squery.

Generated files are written to Deder's `squeryGenerate/sources` output.

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-squery/pkl/SqueryPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/squery@<version>`
