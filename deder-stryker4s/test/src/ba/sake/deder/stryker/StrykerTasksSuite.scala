package ba.sake.deder.stryker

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
}
