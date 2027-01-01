package ba.sake.deder.microbench

class BenchmarkScannerSuite extends munit.FunSuite {

  private def classes(sources: String*): Seq[String] = benchmarkClasses(sources*)._1

  private def benchmarkClasses(sources: String*): (Seq[String], Seq[String]) =
    BenchmarkScanner.benchmarkClasses(sources.zipWithIndex.map((source, i) => s"File$i.scala" -> source))

  test("finds Scala 3 and brace-style benchmark classes") {
    val scala3 =
      """package example
        |
        |import microbench.*
        |
        |@State(Scope.Thread)
        |@BenchmarkMode(Array(Mode.AverageTime))
        |class Indented:
        |  @Param(Array("8", "64")) var size: Int = 0
        |
        |  @Benchmark def run(blackhole: Blackhole): Int = size
        |""".stripMargin
    val braces =
      """package example.nested
        |
        |@State(Scope.Benchmark) final class Braces(val x: Int = 1) extends Object {
        |  @org.openjdk.jmh.annotations.Benchmark
        |  def run(): Int = x
        |}
        |
        |class NotABenchmark {
        |  @BenchmarkMode(Array(Mode.Throughput)) def run(): Int = 1
        |}
        |""".stripMargin
    assertEquals(classes(scala3, braces), Seq("example.Indented", "example.nested.Braces"))
  }

  test("finds classes in indented package blocks") {
    val colon =
      """package a.b:
        |
        |  @State(Scope.Thread)
        |  class Colon:
        |    @Benchmark def run(): Int = 1
        |
        |  package c:
        |    class Nested:
        |      @Benchmark def run(): Int = 1
        |""".stripMargin
    val braces =
      """package a
        |package d {
        |  class Braces {
        |    @Benchmark def run(): Int = 1
        |  }
        |}
        |package e {
        |  class Second { @Benchmark def run(): Int = 1 }
        |}
        |""".stripMargin
    assertEquals(classes(colon, braces), Seq("a.b.Colon", "a.b.c.Nested", "a.d.Braces", "a.e.Second"))
  }

  test("chained package clauses are joined") {
    val source =
      """package a
        |package b
        |
        |class Bench:
        |  @Benchmark def run(): Int = 1
        |""".stripMargin
    assertEquals(classes(source), Seq("a.b.Bench"))
  }

  test("benchmarks inherited from abstract classes and traits in other files") {
    val base =
      """package example
        |
        |abstract class Base[T](n: Int):
        |  @Benchmark def run(): Int = n
        |
        |trait Mixin { @Benchmark def other(): Int = 2 }
        |""".stripMargin
    val concrete =
      """package example
        |
        |class FromBase extends Base[Int](1)
        |final class FromMixin extends Object with example.Mixin
        |class Unrelated extends Object
        |""".stripMargin
    assertEquals(classes(base, concrete), Seq("example.FromBase", "example.FromMixin"))
  }

  test("ignores comments, strings, nested classes and objects") {
    val source =
      """package example
        |
        |// @Benchmark in a comment
        |/* class Commented { @Benchmark def run(): Int = 1 } */
        |class Strings:
        |  val text = "@Benchmark"
        |  val raw = '@'
        |
        |object Holder:
        |  class Nested:
        |    @Benchmark def run(): Int = 1
        |""".stripMargin
    assertEquals(classes(source), Seq.empty)
  }

  test("warns about classes that cannot be benchmarked") {
    val noPackage =
      """class Default:
        |  @Benchmark def run(): Int = 1
        |""".stripMargin
    val hidden =
      """package example
        |
        |private class Hidden:
        |  @Benchmark def run(): Int = 1
        |""".stripMargin
    val (found, warnings) = benchmarkClasses(noPackage, hidden)
    assertEquals(found, Seq.empty)
    assertEquals(warnings.size, 2)
    assert(warnings.exists(_.contains("named package")))
    assert(warnings.exists(_.contains("example.Hidden")))
  }

  test("finds classes whatever the formatting and the characters in strings") {
    val source =
      """package `my-app`.bench
        |
        |  @State(Scope.Thread)
        |  final
        |  class Odd
        |    extends Object:
        |    val quote = '"'
        |    val text = s"${"}"} class X {"
        |    @Benchmark
        |    def run(): Int = 1
        |""".stripMargin
    assertEquals(classes(source), Seq("my-app.bench.Odd"))
  }

  test("warns about a source with a syntax error and still scans the others") {
    val (found, warnings) =
      benchmarkClasses("package a\n\nclass {", "package b\n\nclass Ok { @Benchmark def run(): Int = 1 }")
    assertEquals(found, Seq("b.Ok"))
    assertEquals(warnings.size, 1)
    assert(warnings.head.contains("File0.scala") && warnings.head.contains("line 3"), warnings.head)
  }

  test("generated entry point quotes non-identifier package segments") {
    val source = EntryPoint.source(Seq("example.Bench", "my.type.Bench"))
    assert(source.contains("microbench.suite[_root_.example.Bench]"), source)
    assert(source.contains("microbench.suite[_root_.my.`type`.Bench]"), source)
    assert(source.contains("package microbench.generated"), source)
  }
}
