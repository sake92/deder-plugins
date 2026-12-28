package ba.sake.deder.stryker

import ba.sake.deder.plugin.{DiscoveredFramework, DiscoveredSuite, TestFingerprint}

class StrykerTasksSuite extends munit.FunSuite {

  private def module(id: String, scalaVersion: String = "3.9.0") =
    MutableModule(id, scalaVersion, Seq.empty, os.root / id / "classes", Seq.empty, Seq.empty, Seq.empty)

  private def select(available: Seq[MutableModule], direct: Seq[String], configured: String*) =
    StrykerTasks.selectModules("app-test", "3.9.0", available, direct, configured).map(_.id)

  test("mutates the direct dependencies, or the configured modules") {
    val available = Seq(module("app"), module("core"))
    assertEquals(select(available, Seq("app")), Seq("app"))
    assertEquals(select(available, Seq("app"), "core"), Seq("core"))
  }

  test("fails for modules that cannot be mutated") {
    interceptMessage[RuntimeException](
      "Cannot mutate web: not an enabled Scala module that app-test depends on. Available: app"
    )(select(Seq(module("app")), Seq("app"), "web"))
    val nothing = intercept[RuntimeException](select(Seq(module("core")), Seq("app")))
    assert(nothing.getMessage.startsWith("Nothing to mutate"), nothing.getMessage)
    interceptMessage[RuntimeException](
      "Cannot mutate old: it uses Scala 2.13.18, but app-test uses Scala 3.9.0"
    )(select(Seq(module("old", "2.13.18")), Seq("old")))
  }

  test("Scala 3 modules older than the test runner's Scala are refused") {
    val jars = Seq("stryker4s-testrunner_3-1.1.2.jar", "scala3-library_3-3.9.0.jar")
    interceptMessage[RuntimeException](
      "Cannot mutate old: it uses Scala 3.3.7, but this Stryker4s version needs Scala 3.9 or newer for Scala 3 modules"
    )(StrykerTasks.checkScalaVersions(Seq(module("new"), module("old", "3.3.7")), jars))
    StrykerTasks.checkScalaVersions(Seq(module("new", "3.9.1"), module("scala2", "2.13.18")), jars)
  }

  test("the worker's Scala library is the one the plugin is compiled with") {
    assertEquals(StrykerTasks.pluginScalaVersion, scala.util.Properties.versionNumberString)
  }

  test("mutated classes go right before the normal ones") {
    assertEquals(
      StrykerRun.mutatedClasspath(Seq("/test", "/core", "/lib.jar"), Map("/core" -> "/mutated")),
      Seq("/test", "/mutated", "/core", "/lib.jar")
    )
    intercept[IllegalArgumentException](StrykerRun.mutatedClasspath(Seq("/test"), Map("/core" -> "/mutated")))
  }

  test("worker output lines keep their kind, other lines are debug output") {
    val lines = WorkerOutput.format(WorkerOutput.Warn, "first\n\nlast").linesIterator.toSeq
    assertEquals(lines.map(WorkerOutput.parse), Seq("warn" -> "first", "warn" -> "", "warn" -> "last"))
    assertEquals(WorkerOutput.parse("WARNING: something"), "debug" -> "WARNING: something")
  }

  test("compile errors reach the worker unchanged, in one line") {
    val errors = Seq(
      CompileError("type mismatch;\n found: \"ž\"", Some("C:\\a\\Foo.scala"), Some(3), Some(20)),
      CompileError("bad option", None, None, None)
    )
    val line = CompileErrors.render(errors)
    assertEquals(line.linesIterator.size, 1)
    assertEquals(CompileErrors.parse(line), errors)
    assertEquals(CompileErrors.parse(CompileErrors.render(Seq.empty)), Seq.empty)
  }

  test("paths of errors are relative to the mutated sources") {
    val error = CompileError("no", Some("/out/mutated/core/src/Foo.scala"), Some(3), Some(20))
    val message = error.toStryker(fs2.io.file.Path("/out/mutated"))
    assertEquals((message.path, message.line, message.offset), ("core/src/Foo.scala", 3, Some(20)))
  }

  test("mutated sources replace the original ones") {
    val root = os.temp.dir()
    val (a, b) = (root / "core" / "src" / "A.scala", root / "core" / "src" / "B.scala")
    val mutatedA = root / "out" / "core" / "src" / "A.scala"
    os.write(mutatedA, "", createFolders = true)
    assertEquals(StrykerTasks.mutatedSources(Seq(a, b), root, root / "out"), Seq(mutatedA, b))
  }

  test("test frameworks without tests are left out") {
    val suite = DiscoveredSuite("a.ATest", TestFingerprint.annotated("org.junit.Test", isModule = false))
    assertEquals(
      StrykerTasks.jobFrameworks(
        Seq(DiscoveredFramework("JUnit", "com.novocode.JUnitFramework", Seq(suite)), DiscoveredFramework("munit", "m.F", Seq.empty))
      ),
      Seq(
        JobFramework(
          "com.novocode.JUnitFramework",
          Seq(JobSuite("a.ATest", JobFingerprint.Annotated("org.junit.Test", isModule = false)))
        )
      )
    )
  }
}
