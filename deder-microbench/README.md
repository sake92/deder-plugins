# Deder Microbench plugin

Run JMH-style benchmarks on the JVM, Scala Native and Scala.js with the [Scala Microbenchmark Harness](https://github.com/WojciechMazur/scala-microbench-harness) (SMH). The same benchmark sources and the same tasks work on all three platforms.

Enable the plugin for the benchmark modules and add the SMH library to their dependencies. See [the consumer example](examples/consumer/deder.pkl), which builds one shared source folder as a JVM, a Scala Native and a Scala.js module.

```pkl
import "https://sake92.github.io/deder-plugins/config/deder-microbench/early-access/MicrobenchPlugin.pkl" as Microbench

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
deder exec -t microbenchList -m benchmarks-jvm
deder exec -t microbenchRun -m benchmarks-native -- ExampleBenchmark -wi 3 -i 5 -f 2
deder exec -t microbenchRun -m benchmarks-js -- ExampleBenchmark -rf json -rff results.json
```

Arguments after `--` are JMH options. Benchmarks use the JMH annotations from `import microbench.*`.

How it works:

- The `microbenchGenerate` source generator scans the module's Scala sources for top-level classes with `@Benchmark` methods, including ones inherited from classes or traits in the same module. It writes `microbench.generated.BenchmarkMain`, which calls `microbench.run(args)(suite[...])`. Deder generates sources before compiling, so the scan works on the source text. Use `benchmarkClasses` to add classes it misses, and `excludedClasses` to leave some out.
- JVM modules run the entry point with the module's runtime classpath and JDK. This uses SMH's own JVM harness, not upstream JMH; use the `jmh` plugin for upstream JMH.
- Scala Native modules are linked with `fullNativeLink` (release-full with full LTO), whatever the module's `mode` is. Set `multithreading = true` for multithreaded benchmarks. SMH 1.0.x is built with Scala Native 0.5.13, so use `scalaNativeVersion = "0.5.13"` with a Deder version that links with the module's Scala Native version (early-access; Deder 0.23 always links with 0.5.12 and fails with `Unknown field java.lang.Class`).
- Scala.js modules are linked with `fullLinkJs` and run with Node.js (`node`, or the `node` setting).
- On Scala Native and Scala.js the linked main class must be the generated entry point. It is selected automatically when it is the module's only main method; otherwise set `mainClass = "microbench.generated.BenchmarkMain"`.

Benchmark classes must be top-level classes in a named package and must not be private. Deder does not guarantee exclusive benchmark execution, so avoid running other workloads during measurement.

For local development, publish this plugin with `deder exec -t publishLocal -m deder-microbench` before running the example.
