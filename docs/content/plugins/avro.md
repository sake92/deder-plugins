---
title: Avro
description: Generate Scala case classes from Avro schemas
pagination:
  enabled: false
layout: page.html
---

# Avro

Generates Scala case classes from [Avro](https://avro.apache.org/) schemas with [avrohugger](https://github.com/julianpeeters/avrohugger), like sbt-avrohugger and mill-avro do.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.28.0" }
  ["avro"] { uri = "package://sake92.github.io/deder-plugins/pkl/avro@0.10.0" }
}
```

```pkl
import "@avro/AvroPlugin.pkl" as A

plugins {
  new A.AvroPlugin {}
}

modules {
  new ScalaModule {
    id = "app"
    scalaVersion = "3.9.0"
  }
}
```

Put your Avro files in the module's `avro/` directory (`src/main/avro/` with the Maven layout). There is nothing to run by hand: `compile` generates the code first, and generates it again only when an Avro file or the config changes.

The namespace of a schema becomes the package. `avro/customer.avsc`:

```json
{
  "type": "record",
  "name": "Customer",
  "namespace": "example.shop",
  "fields": [
    { "name": "name", "type": "string" },
    { "name": "tags", "type": { "type": "array", "items": "string" }, "default": [] }
  ]
}
```

becomes:

```scala
package example.shop

final case class Customer(name: String, tags: Seq[String] = Seq())
```

The plugin reads these files:

| Extension | Content |
|-----------|---------|
| `.avsc` | A JSON schema. It can use types of other `.avsc` files by full name, in any order. |
| `.avdl` | Avro IDL. Types of other files need an `import`, relative to the file. |
| `.avpr` | A JSON protocol. |
| `.avro` | A data file: its schema is used. |

## Tasks

| Task | What it does |
|------|--------------|
| `avroSourceFiles` | Lists the Avro files in `inputDirs`. |
| `avroGenerate` | Runs avrohugger and adds the generated code to the module's sources. Cached. |
| `avroConfig` | The module's merged config and Scala version. It exists so that a config change regenerates the code. |

They exist for Scala, Scala.js and Scala Native modules, and their test modules. Generated files go to `.deder/out/<module>/avroGenerate/`.

## Formats

- `standard` (the default) generates plain case classes, which need no library. Use it with your own or a library's serialization.
- `specific` generates case classes that extend Avro's `SpecificRecordBase`, for Avro's own serialization, e.g. with Kafka. Their fields are mutable (`var`), and enums are Java enums.

The plugin doesn't add libraries to your module. The `specific` format needs `avro`:

```pkl
plugins {
  new A.AvroPlugin {
    config {
      modules {
        ["events"] { format = "specific" }
      }
    }
  }
}

modules {
  new ScalaModule {
    id = "events"
    scalaVersion = "3.9.0"
    jvmOptions { "-Dorg.apache.avro.SERIALIZABLE_PACKAGES=example.events" }
    deps {
      "org.apache.avro:avro:1.12.2"
    }
  }
}
```

Avro 1.12.2 loads generated classes only from packages you trust. Without the `jvmOptions` line above, reading or writing them fails with `SecurityException: Forbidden example.events.Event!`.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `namespaceMapping { ... }` adds to the default, `namespaceMapping = new Mapping { ... }` replaces it. Paths are relative to the module root.

| Field | Default | Purpose |
|-------|---------|---------|
| `enabled` | `true` | Generate code for this module. |
| `avrohuggerVersion` | `"2.19.0"` | avrohugger version. |
| `inputDirs` | `{}` | Directories with Avro files. Empty means `avro`, or `src/main/avro` / `src/test/avro` with the Maven layout. |
| `format` | `"standard"` | `standard` or `specific`, see above. |
| `namespaceMapping` | `{}` | Packages for Avro namespaces, e.g. `["com.example"] = "example.model"`. A `*` at the end matches a prefix: `["com.example.*"]`. |
| `types` | `{}` | Scala types of Avro types, see below. |

### Types

The values are avrohugger's names. The first one is the default.

| Field | Values |
|-------|--------|
| `recordType` | `ScalaCaseClass`, `ScalaCaseClassWithSchema` |
| `fixedType` | `ScalaCaseClassWrapper`, `ScalaCaseClassWrapperWithSchema` |
| `enumType` | `ScalaEnumeration`, `JavaEnum`, `ScalaCaseObjectEnum`, `EnumAsScalaString`, `Scala3Enum`. The `specific` format supports only `JavaEnum` (its default) and `EnumAsScalaString`. |
| `unionType` | `OptionEitherShapelessCoproduct`, `OptionShapelessCoproduct`, `OptionalShapelessCoproduct`, `OptionScala3UnionType` |
| `arrayType` | `ScalaSeq`, `ScalaList`, `ScalaVector`, `ScalaArray` |
| `protocolType` | `NoTypeGenerated`, `ScalaADT` (the types of a protocol extend a sealed trait) |
| `decimalType` | `ScalaBigDecimal`, `ScalaBigDecimalWithPrecision` |
| `decimalRoundingMode` | None, or `HALF_UP`, `HALF_EVEN`, ... (the names of `BigDecimal.RoundingMode`) |
| `dateType` | `JavaTimeLocalDate`, `JavaSqlDate`, `UnderlyingPrimitive` (Avro's `Int` or `Long`) |
| `timeMillisType` | `JavaTimeLocalTime`, `JavaSqlTime`, `UnderlyingPrimitive` |
| `timeMicrosType` | `JavaTimeLocalTime`, `UnderlyingPrimitive` |
| `timestampMillisType` | `JavaTimeInstant`, `JavaSqlTimestamp`, `UnderlyingPrimitive` |
| `timestampMicrosType` | `JavaTimeZonedDateTime`, `UnderlyingPrimitive` |
| `localTimestampMillisType`, `localTimestampMicrosType` | `JavaTimeLocalDateTime`, `UnderlyingPrimitive` |

The types `...WithSchema` need `avro`. `OptionEitherShapelessCoproduct` makes a union of two types an `Either`, and a larger one a shapeless 2 `Coproduct`, which needs shapeless and so Scala 2. For Scala 3, use union types and enums:

```pkl
plugins {
  new A.AvroPlugin {
    config {
      defaults {
        types {
          unionType = "OptionScala3UnionType"
          enumType = "Scala3Enum"
        }
      }
    }
  }
}
```

## How it works

- avrohugger runs in its own JVM. Its JARs never reach your classpath.
- An Avro file with an error fails the build with its path, e.g. `avro/order.avsc: Undefined schema: example.shop.Custmer`.

## Limitations

- `.avsc` files that use each other's types fail: move those types to one file.
- An `.avdl` file can import files outside `inputDirs`, but a change to only the imported file does not regenerate the code. Add its directory to `inputDirs`.
- `.avdl` imports are not looked up in the module's resources or dependencies.
- Java modules are not supported.
