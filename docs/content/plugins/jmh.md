---
title: JMH
description: Run Java and Scala microbenchmarks
pagination:
  enabled: false
layout: page.html
---

# JMH

Runs Java and Scala microbenchmarks with [JMH](https://openjdk.org/projects/code-tools/jmh/). Enable the plugin for a dedicated benchmark module and add `org.openjdk.jmh:jmh-core` at the same version as `jmhVersion` to that module's dependencies.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["jmh"] { uri = "package://sake92.github.io/deder-plugins/pkl/jmh@0.10.0" }
}
```

```pkl
import "@jmh/JmhPlugin.pkl" as Jmh

plugins {
  new Jmh.JmhPlugin {
    config { modules { ["benchmarks"] { enabled = true } } }
  }
}
```

```sh
deder exec -t jmhList -m benchmarks
deder exec -t jmhRun -m benchmarks -- -wi 3 -i 3 -f 1 '.*ExampleBenchmark.*'
```

Arguments after `--` are passed to JMH. Generation follows module compilation and rebuilds the benchmark harness for each invocation. The runner uses the project's working directory and selected JDK. Avoid other workloads during measurement; Deder does not guarantee exclusive benchmark execution.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `jvmOptions { ... }` adds to the default, `jvmOptions = new Listing { ... }` replaces it.

| Field | Default | Purpose |
|---|---|---|
| `enabled` | `false` | Enable benchmark tasks. |
| `jmhVersion` | `"1.37"` | JMH version. |
| `jvmOptions` | empty | JVM options for the generator and JMH launcher. JMH fork options can be passed as JMH arguments or annotations. |

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-jmh/pkl/JmhPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/jmh@<version>`
