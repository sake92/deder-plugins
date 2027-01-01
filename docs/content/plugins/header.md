---
title: Header
description: Create and check license headers in source files
pagination:
  enabled: false
layout: page.html
---

# Header

Adds a license header to the top of every Java and Scala source file and checks that it is there, like [sbt-header](https://github.com/sbt/sbt-header). Works for JVM, Scala.js and Scala Native modules and their test modules.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["header"] { uri = "package://sake92.github.io/deder-plugins/pkl/header@0.10.0" }
}
```

```pkl
import "@header/HeaderPlugin.pkl" as Header

plugins {
  new Header.HeaderPlugin {
    config {
      defaults {
        license = "Apache-2.0"
        copyrightOwner = "Example Corp"
        copyrightYear = "2026"
      }
    }
  }
}
```

- `deder exec -t headerCreate` adds the header to files that don't have it and replaces outdated ones.
- `deder exec -t headerCheck` fails and lists the files whose header is missing or different. Run it in CI.

Add `-m <module-id>` to run either task for one module. Only the module's own sources are touched, not generated ones.

With the config above, a file starts with:

```scala
/*
 * Copyright 2026 Example Corp
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * ...
 */

package com.example
```

## Header text

Built-in notices, by SPDX identifier: `Apache-2.0`, `MIT`, `BSD-2-Clause`, `BSD-3-Clause`, `MPL-2.0`, `GPL-3.0-or-later`, `GPL-3.0-only`, `LGPL-3.0-or-later`, `LGPL-3.0-only`, `AGPL-3.0-or-later` and `AGPL-3.0-only`.

For a short header, or a license without a built-in notice, set `spdx = true`. Any SPDX identifier then works:

```pkl
defaults {
  license = "EPL-2.0"
  spdx = true
  copyrightOwner = "Example Corp"
}
```

```scala
/*
 * Copyright Example Corp
 *
 * SPDX-License-Identifier: EPL-2.0
 */
```

For any other header, set `text`. It is written as is inside the comment, without blank lines around it, and takes precedence over `license`:

```pkl
defaults {
  text = """
    Copyright 2026 Example Corp. All rights reserved.
    Proprietary and confidential.
    """
}
```

## Existing headers

A file that already starts with the expected header is left alone. Otherwise `headerCreate` looks at the leading comment of the configured style (a `/* ... */` block comment for `"block"`, consecutive `//` lines for `"line"`) and replaces it when it is an old header: it contains a phrase of a copyright or license notice, like "Copyright" or "Licensed under", or starts with the same line as the new header. Any other comment is kept below the header. So when you change the first line of a custom `text` without such a phrase, remove the old headers yourself. A leading Scaladoc or Javadoc comment (`/** ... */`) and Scala CLI `//> using` directives are not headers, so the header goes above them. A byte order mark and a shebang line stay first. Line endings are kept.

Source files must be UTF-8. Both tasks fail and list the files that are not, without changing any file of the module: convert them, or add them to `excludes`.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `excludes { ... }` adds to the globs of `defaults`, `excludes = new Listing { ... }` replaces them.

| Field | Default | Purpose |
|---|---|---|
| `enabled` | `true` | Enable both tasks. |
| `license` | none | SPDX identifier of the license. |
| `copyrightOwner` | none | Copyright holder. Leave unset to write no copyright line. |
| `copyrightYear` | none | Year or range in the copyright line, e.g. `"2019-2026"`. |
| `spdx` | `false` | Write only an `SPDX-License-Identifier` line instead of the notice. |
| `text` | none | Custom header text; takes precedence over `license`. With the `"block"` style it must not contain `/*` or `*/`. |
| `commentStyle` | `"block"` | `"block"` (`/* ... */`) or `"line"` (`//`). |
| `excludes` | empty | Globs of files to skip, relative to the module root, e.g. `"src/generated/**"`. |

To skip a whole module, e.g. a test module:

```pkl
modules {
  ["my-app-test"] { enabled = false }
}
```

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-header/pkl/HeaderPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/header@<version>`
