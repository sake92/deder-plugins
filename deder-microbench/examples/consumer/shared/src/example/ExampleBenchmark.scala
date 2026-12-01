package example

import microbench.*

@State(Scope.Thread)
@BenchmarkMode(Array(Mode.AverageTime))
class ExampleBenchmark:
  @Param(Array("8", "64"))
  var size: Int = 0

  @Benchmark
  def sum(blackhole: Blackhole): Unit =
    var i = 0
    var total = 0
    while i < size do
      total += i
      i += 1
    blackhole.consume(total)
