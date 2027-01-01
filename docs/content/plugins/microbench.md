---
title: Microbench
description: Run benchmarks on the JVM, Scala Native and Scala.js
pagination:
  enabled: false
layout: page.html
---

# Microbench

Runs JMH-style benchmarks on the JVM, Scala Native and Scala.js with the [Scala Microbenchmark Harness](https://github.com/WojciechMazur/scala-microbench-harness) (SMH). The same benchmark sources and the same tasks work on every platform.

With Deder 0.29.0 or newer, version 0.9.0 of this plugin works only on the JVM. Scala Native and Scala.js need the first release after it.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["microbench"] { uri = "package://sake92.github.io/deder-plugins/pkl/microbench@0.10.0" }
}
```

```pkl
import "@microbench/MicrobenchPlugin.pkl" as Microbench

local const microbench = new Microbench.MicrobenchPlugin {
  config {
    defaults { microbenchVersion = "1.0.1" }
    modules { ["benchmarks"] { enabled = true } }
  }
}

plugins { microbench }

modules {
  new ScalaModule {
    id = "benchmarks"
    // ...
    deps { ...microbench.deps() }
  }
}
```

The SMH version is set once, in the plugin config (`microbenchVersion`), and is the same for all modules. `microbench.deps()` gives the library at that version. Plugins cannot add dependencies to modules themselves, so benchmark modules need it in their `deps`; the plugin checks that the library at the configured version is on the module's classpath.

```sh
deder exec -t microbenchList -m benchmarks
deder exec -t microbenchRun -m benchmarks -- ExampleBenchmark -wi 3 -i 5 -f 2
```

Arguments after `--` are JMH options. A source generator scans the module's Scala sources for top-level classes with `@Benchmark` methods, including inherited ones, and generates the entry point `microbench.generated.BenchmarkMain`. JVM modules run it with SMH's own harness. Scala Native modules are linked with release-full mode and full LTO. Scala.js modules are fully linked and run with Node.js. On Scala Native and Scala.js the generated entry point must be the linked main class: it is picked automatically when it is the only main method, otherwise set `mainClass = "microbench.generated.BenchmarkMain"`.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `jvmOptions { ... }` adds to the default, `jvmOptions = new Listing { ... }` replaces it.

| Field | Default | Purpose |
|---|---|---|
| `enabled` | `false` | Generate the entry point and enable the benchmark tasks. |
| `microbenchVersion` | `"1.0.1"` | SMH library version for all modules (`defaults` only), used by `deps()` and checked on the module's classpath. |
| `benchmarkClasses` | empty | Fully qualified benchmark classes added to the ones found in sources. |
| `excludedClasses` | empty | Fully qualified classes left out of the entry point. |
| `jvmOptions` | empty | JVM options for the benchmark launcher (JVM modules). |
| `node` | `"node"` | Node.js executable (Scala.js modules). |
| `nodeOptions` | empty | Node.js options (Scala.js modules). |

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-microbench/pkl/MicrobenchPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/microbench@<version>`
