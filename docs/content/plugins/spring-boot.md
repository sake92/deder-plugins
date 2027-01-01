---
title: Spring Boot
description: Spring Boot plugin tasks and schema
pagination:
  enabled: false
layout: page.html
---

# Spring Boot

Bundles a Spring Boot 3.x application into an executable jar and runs it.
Only Java and Scala modules are supported (not test modules).

The jar is written by Spring Boot's own `spring-boot-loader-tools` (`Repackager`), a dependency of this plugin.
The launcher classes are bundled in that library, so the plugin version decides which Spring Boot launcher version is embedded.

The jar uses Spring Boot's layout, so it is started by `JarLauncher` and its `LaunchedClassLoader`:

- `BOOT-INF/classes/` classes and resources of the module
- `BOOT-INF/lib/` jars of the modules it depends on, and dependency jars (stored uncompressed, nested)
- `BOOT-INF/classpath.idx` classpath index
- `org/springframework/boot/loader/` launcher classes
- `Main-Class: org.springframework.boot.loader.launch.JarLauncher`, `Start-Class: <your main class>`

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["spring-boot"] { uri = "package://sake92.github.io/deder-plugins/pkl/spring-boot@0.10.0" }
}
```

Add it to your plugins list:
```pkl
import "@spring-boot/SpringBootPlugin.pkl" as SB

plugins {
  new SB.SpringBootPlugin {
    config {
      defaults {
        jvmOptions { "-Xmx512m" }
      }
    }
  }
}
```

Dependencies are not managed by the plugin (no BOM support yet), declare the versions in your module.

Here are the defaults if you need to tweak them:
```pkl
plugins {
  new SB.SpringBootPlugin {
    config {
      defaults {
        enabled = true
        mainClass = null // falls back to the module's mainClass
        jvmOptions {} // used by springBootRun
      }
    }
  }
}
```

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `jvmOptions { ... }` adds to the default, `jvmOptions = new Listing { ... }` replaces it.

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-spring-boot/pkl/SpringBootPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/spring-boot@<version>`

## Tasks

- `springBootConfig` returns the config that changes the jar; it exists so that a config change rebuilds it
- `springBootRunConfig` returns a hash of the whole config; it exists so that `springBootRun` runs again in watch mode when `jvmOptions` change
- `springBootModuleJars` lists the jars of the module and of the modules it depends on
- `springBootJar` builds `<module>-spring-boot.jar` in the task output dir
- `springBootRun` builds the jar and runs it with `java -jar` in your terminal, until it ends or you press Ctrl-C; extra args are passed to the app
