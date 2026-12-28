package ba.sake.deder.stryker

class MutatedCompilerSuite extends munit.FunSuite {

  test("Scala 2 errors are read with their offset, from the caret") {
    val source = "object Foo {\n  val a = 1\n  val x: Int = \"a\"\n  val y = b\n}\n"
    val output =
      """/src/Foo.scala:2: warning: something
        |  val a = 1
        |      ^
        |/src/Foo.scala:3: error: type mismatch;
        | found   : String("a")
        | required: Int
        |  val x: Int = "a"
        |               ^
        |/src/Foo.scala:4: error: not found: value b
        |  val y = b
        |          ^
        |2 errors
        |""".stripMargin
    assertEquals(
      MutatedCompiler.parseScala2Errors(output, _ => source),
      Seq(
        CompileError("type mismatch;", "/src/Foo.scala", 3, Some(source.indexOf("\"a\""))),
        CompileError("not found: value b", "/src/Foo.scala", 4, Some(source.indexOf("b\n")))
      )
    )
  }

  test("paths of errors are relative to the mutated sources") {
    val error = CompileError("no", "/out/mutated/core/src/Foo.scala", 3, Some(20))
    assertEquals(error.toStryker(fs2.io.file.Path("/out/mutated")).path, "core/src/Foo.scala")
  }
}
