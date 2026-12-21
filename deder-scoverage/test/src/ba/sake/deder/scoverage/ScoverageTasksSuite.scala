package ba.sake.deder.scoverage

class ScoverageTasksSuite extends munit.FunSuite {

  private val root = os.root / "project"

  private def module(id: String) =
    InstrumentedModule(id, "3.9.0", "2.5.2", root / id / "classes", root / id / "instrumented", root / id / "data",
      Seq(root / id / "src"))

  test("instrumented classes come right before the classes they shadow") {
    val (a, b) = (module("a"), module("b"))
    val classpath = Seq(root / "test/classes", a.classesDir, root / "lib.jar", b.classesDir)
    assertEquals(
      ScoverageTasks.testClasspath(classpath, Seq(a, b)),
      Seq(root / "test/classes", a.instrumentedDir, a.classesDir, root / "lib.jar", b.instrumentedDir, b.classesDir)
    )
  }

  test("an instrumented module missing from the test classpath is an error, not silent zero coverage") {
    val error = intercept[RuntimeException](ScoverageTasks.testClasspath(Seq(root / "lib.jar"), Seq(module("a"))))
    assert(error.getMessage.contains("a"), error.getMessage)
  }
}

class InstrumentedModuleJsonSuite extends munit.FunSuite {
  import ba.sake.tupson.{*, given}

  test("instrumented modules round-trip through JSON") {
    val root = os.root / "p"
    val m = InstrumentedModule("a", "3.9.0", "2.5.2", root / "c", root / "i", root / "d", Seq(root / "s1", root / "s2"))
    assertEquals(m.toJson().parseJson[InstrumentedModule], m)
  }
}
