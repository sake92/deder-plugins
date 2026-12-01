package example

import microbench.*

abstract class StringBenchmark:
  @Benchmark
  def concat(): String = "a" + prefix

  def prefix: String

@State(Scope.Benchmark)
class InheritedBenchmark extends StringBenchmark:
  def prefix: String = "b"
