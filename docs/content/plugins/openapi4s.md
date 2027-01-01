---
title: OpenAPI4s
description: Generate editable Scala sources from OpenAPI and JSON Schema
pagination:
  enabled: false
layout: page.html
---

# OpenAPI4s

Generates editable Scala 3 models, server code, and clients using [OpenAPI4s](https://github.com/sake92/openapi4s).

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["openapi4s"] { uri = "package://sake92.github.io/deder-plugins/pkl/openapi4s@0.10.0" }
}
```

```pkl
import "@openapi4s/Openapi4sPlugin.pkl" as OA

plugins {
  new OA.Openapi4sPlugin {
    config { defaults { basePackage = "com.example.api" } }
  }
}
```

Run `deder exec -t openapi4sGenerate -m <module-id>`. Modules without an `input` set and without the default `openapi.json` are skipped; an `input` that is set but missing fails the task. Generation is explicit and writes editable files to the module's first source directory by default. Add the libraries required by the selected generated backends to the module's dependencies. Review regenerated files for changes to hand-written code. With `--watch` it runs again when the config or a local `input` changes; files that the document references with `$ref` are not watched, unless `input` is a directory with them.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `tags { ... }` adds to the default, `tags = new Listing { ... }` replaces it. Paths are relative to the module root unless absolute. An `input` starting with `http://` or `https://` is fetched by OpenAPI4s on every run.

| Field | Default | Purpose |
|---|---|---|
| `enabled` | `true` | Enable generation. |
| `basePackage` | `""` | Required Scala package for generated sources. |
| `models` | `"tupson"` | Model backend: `tupson` or `circe`. |
| `framework` | `"sharaf"` | Server framework: `sharaf`, `http4s`, or `none`. |
| `client` | `"none"` | Client backend: `sttp` or `none`. |
| `validation` | `"none"` | Validation backend: `none`, `iron`, or `validson`. |
| `tags` | empty | Client tags; empty includes all tags. |
| `input` | first resource directory + `/openapi.json` | OpenAPI document, JSON Schema file, or JSON Schema directory; or an `http(s)://` URL of an OpenAPI document or JSON Schema. |
| `targetDir` | first source directory | Output base directory. |
| `version` | `"0.11.0"` | OpenAPI4s CLI version. |

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-openapi4s/pkl/Openapi4sPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/openapi4s@<version>`
