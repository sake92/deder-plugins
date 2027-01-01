---
title: mdoc
description: Typechecked Markdown documentation
pagination:
  enabled: false
layout: page.html
---

# mdoc

Compiles and runs the Scala code fences in Markdown docs with [mdoc](https://scalameta.org/mdoc/), and writes the Markdown with their results. Docs that no longer compile fail the build. For API docs (Scaladoc), use Deder's built-in `docSite` task.

Enable the plugin for the Scala module whose classpath the docs should see. That module sees its `moduleDeps` too, so a separate docs module that depends on your library modules keeps docs-only dependencies and helpers out of them:

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["mdoc"] { uri = "package://sake92.github.io/deder-plugins/pkl/mdoc@0.10.0" }
}
```

```pkl
import "@mdoc/MdocPlugin.pkl" as Mdoc

plugins {
  new Mdoc.MdocPlugin {
    config {
      modules {
        ["site"] {
          enabled = true
          variables { ["VERSION"] = "1.2.3" }
        }
      }
    }
  }
}
```

````markdown
# Greeter @VERSION@

```scala mdoc
example.Greeter.greet("World")
```
````

```sh
deder exec -t mdoc -m site
```

This reads `docs/` and writes `.deder/out/site/mdoc/site/`:

````markdown
# Greeter 1.2.3

```scala
example.Greeter.greet("World")
// res0: String = "Hello, World!"
```
````

Markdown files are processed and other files are copied as they are. All of mdoc's [modifiers](https://scalameta.org/mdoc/docs/modifiers.html) work, e.g. `mdoc:silent`, `mdoc:fail` and `mdoc:compile-only`. `mdoc:js` (Scala.js) is not supported.

## A README from a template

Write the README into the repository, and check in CI that it is up to date:

```pkl
["core"] {
  enabled = true
  input = "docs/README.md"
  output = "README.md"
}
```

```sh
deder exec -t mdoc -m core       # writes README.md
deder exec -t mdocCheck -m core  # fails when README.md differs from what mdoc would write
```

## Tasks

| Task | Module types | Purpose |
|---|---|---|
| `mdoc` | Scala | Runs mdoc on `input` and writes `output`. Fails when a code fence fails. Runs on every invocation. |
| `mdocCheck` | Scala | Like `mdoc`, but writes nothing: fails when the files in `output` are missing or differ from what mdoc would write. Needs `output`. |
| `mdocSourceFiles` | Scala | The files under `input`. |
| `mdocConfig` | Scala | A hash of the module's merged config. It exists so that the tasks run again in watch mode when the config changes. |

mdoc runs in its own JVM, with the module's `javaHome`. Its Scala compiler is raised to the module's `scalaVersion` (Scala 2.12, 2.13 and 3), and the code fences get the module's `scalacOptions`. Compiler plugins (`scalacPluginDeps`) are not passed to mdoc: add `-Xplugin:` options to `scalacOptions` if the docs need them. The code fences run on mdoc's Scala library, which can be newer than the module's.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `scalacOptions { ... }` adds to the default, `scalacOptions = new Listing { ... }` replaces it.

| Field | Default | Purpose |
|---|---|---|
| `enabled` | `false` | Add the mdoc tasks to the module. |
| `mdocVersion` | `"2.10.0"` | mdoc version. |
| `input` | `"docs"` | Markdown directory or file, relative to the project root. |
| `output` | `null` | Directory or file to write, relative to the project root; a directory when `input` is one. `null` writes to `.deder/out/<module>/mdoc/site/`, which `mdoc` empties first. |
| `variables` | empty | Replace `@NAME@` in the Markdown. |
| `scalacOptions` | empty | Compiler options for the code fences, after the module's own `scalacOptions`. |
| `jvmOptions` | empty | JVM options for the mdoc process, e.g. `"-Xmx2g"`. |
| `extraArgs` | empty | More [mdoc options](https://scalameta.org/mdoc/docs/installation.html#help), e.g. `"--check-link-hygiene"` or `"--exclude"`, `"drafts/**"`. |

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-mdoc/pkl/MdocPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/mdoc@<version>`
