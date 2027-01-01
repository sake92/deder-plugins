---
title: Java Format
description: Format Java source files and sort their imports
pagination:
  enabled: false
layout: page.html
---

# Java Format

Formats Java source files and checks that they are formatted, with [google-java-format](https://github.com/google/google-java-format) or [palantir-java-format](https://github.com/palantir/palantir-java-format). Both also sort imports and remove unused ones. Works for Java and Scala JVM modules and their test modules. Scala files are left alone: use Deder's built-in `fmt` for them.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["java-format"] { uri = "package://sake92.github.io/deder-plugins/pkl/java-format@0.9.1-SNAPSHOT" }
}
```

```pkl
import "@java-format/JavaFormatPlugin.pkl" as JF

plugins {
  new JF.JavaFormatPlugin {
    config {
      defaults { style = "google" }
    }
  }
}
```

- `deder exec -t javaFormat` formats the files.
- `deder exec -t javaFormatCheck` fails and lists the files that are not formatted. Run it in CI.

Add `-m <module-id>` to run either task for one module. Only the module's own sources are touched, not generated ones.

A file with a syntax error fails both tasks. `javaFormat` still formats the module's other files.

## Styles

| `style` | Formatter | Indentation | Line length |
|---|---|---|---|
| `"google"` | google-java-format | 2 spaces | 100 |
| `"aosp"` | google-java-format | 4 spaces | 100 |
| `"palantir"` | palantir-java-format | 4 spaces | 120 |

These formatters have few settings, on purpose. The order of imports is part of the style and can't be configured.

To adopt only the import rules, without reformatting the code, set `importsOnly = true`.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `excludes { ... }` adds to the globs of `defaults`, `excludes = new Listing { ... }` replaces them.

| Field | Default | Purpose |
|---|---|---|
| `enabled` | `true` | Enable both tasks. |
| `style` | `"google"` | `"google"`, `"aosp"` or `"palantir"`. |
| `formatterVersion` | tested version | Version of google-java-format, or of palantir-java-format for `"palantir"`. Set it so that a plugin update doesn't reformat your code. |
| `importsOnly` | `false` | Only sort imports and remove unused ones. |
| `options` | empty | More command line options of the formatter, e.g. `"--skip-sorting-imports"`, `"--skip-removing-unused-imports"` or `"--skip-reflowing-long-strings"`. |
| `excludes` | empty | Globs of files to skip, relative to the module root, e.g. `"src/generated/**"`. |

The formatter runs on the JDK of the Deder server and parses the code with its `javac`. So sources with newer syntax than that JDK knows can't be formatted, even if the module sets `javaHome`.

## Markdown doc comments

When Deder runs on JDK 23 or newer, `javac` parses `///` comments as Markdown docs. Known problems with the default formatter versions, seen on JDK 25:

- palantir-java-format can wrap a long `///` line without repeating the `///`. It usually notices this and fails with a syntax error in a file that has none. Use `"google"` or `"aosp"` for such code.
- Both formatters can crash on some `///` comments with links, because of a bug in the JDK. google-java-format then doesn't name the file.

Add such files to `excludes`.

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-java-format/pkl/JavaFormatPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/java-format@<version>`
