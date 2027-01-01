---
title: missinglink
description: Find calls to classes and methods missing from the runtime classpath
pagination:
  enabled: false
layout: page.html
---

# missinglink

Finds calls to classes and methods that are missing from a module's runtime classpath, using [missinglink](https://github.com/spotify/missinglink).

Such calls compile fine, then fail at runtime with `NoSuchMethodError` or `NoClassDefFoundError`. It usually happens when dependency resolution picks a newer version of a library than the one your code or one of your dependencies was built against, and that version dropped a class or method.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["missinglink"] { uri = "package://sake92.github.io/deder-plugins/pkl/missinglink@0.10.0" }
}
```

```pkl
import "@missinglink/MissinglinkPlugin.pkl" as ML

plugins {
  new ML.MissinglinkPlugin {}
}
```

Run `deder exec -t missinglinkCheck` for all modules, or add `-m <module-id>`. The task exists for Java and Scala JVM modules and their test modules. It fails when it finds conflicts and lists them by category, artifact and calling class:

```
missinglink: 1 conflict(s) found in app
Category: Method being called not found
  In artifact: classes
    In class: app.Main
      In method:  run():3
      Call to: lib.Api.removed()
      Problem: Method not found: lib.Api.removed()
      Found in: lib-2.0.0.jar
```

Set `failOnConflicts = false` to only log them.

## What is checked

By default, only calls made by the module's own classes are checked. Set `scanDependencies = true` to also check the calls made by every dependency. Dependencies often call optional libraries that are not on your classpath, so expect noise, and narrow it down with the filters below.

Only code reachable from the checked classes counts: a dependency's broken method that nothing calls is not reported.

JDK classes come from the JDK that runs the Deder server.

## Filters

Package filters match the package of the calling class (`source`) or the called class (`destination`). A filter also matches subpackages, unless `subpackages = false`:

```pkl
config {
  defaults {
    scanDependencies = true
    // report only conflicts in Curator's code
    targetSourcePackages { new { name = "org.apache.curator" } }
    // never report calls into this package
    ignoreDestinationPackages { new { name = "com.example.optional"; subpackages = false } }
  }
}
```

`ignoreSourcePackages` and `targetSourcePackages` cannot both be set for the same module, and neither can `ignoreDestinationPackages` and `targetDestinationPackages`. The plugin fails to start if they are.

`excludedDependencies` leaves dependencies out of the analysis. Their classes are not checked, but they still resolve calls from other code. A dependency is matched by its Maven organization and a prefix of its artifact name, so `name = "cats-core"` also matches `cats-core_3`. Leave `name` empty to match every artifact of the organization:

```pkl
excludedDependencies {
  new { organization = "org.apache.zookeeper" }
}
```

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `ignoreSourcePackages { ... }` adds to the default, `ignoreSourcePackages = new Listing { ... }` replaces it.

| Field | Default | Purpose |
|---|---|---|
| `enabled` | `true` | Enable the check. |
| `failOnConflicts` | `true` | Fail the task when conflicts are found. |
| `scanDependencies` | `false` | Also check the calls made by dependencies. |
| `ignoreSourcePackages` | empty | Leave out conflicts whose calling class is in these packages. |
| `targetSourcePackages` | empty | Report only conflicts whose calling class is in these packages. |
| `ignoreDestinationPackages` | empty | Leave out conflicts whose called class is in these packages. |
| `targetDestinationPackages` | empty | Report only conflicts whose called class is in these packages. |
| `excludedDependencies` | empty | Dependencies whose classes are not checked. |

missinglink-core 0.2.11 is bundled and runs in-process.

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-missinglink/pkl/MissinglinkPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/missinglink@<version>`
