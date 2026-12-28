package ba.sake.deder.stryker

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Stryker4s

class StrykerSettingsSuite extends munit.FunSuite {

  private def config(text: String) =
    PluginConfigEvaluator.evaluate(PluginSchema.file, text, classOf[Stryker4s]).config

  test("defaults are Stryker4s' own") {
    assertEquals(
      StrykerSettings.forModule("app-test", config("")),
      StrykerSettings(
        enabled = true,
        stryker4sVersion = "1.1.2",
        mutateModules = Seq.empty,
        mutate = Seq.empty,
        testFilter = Seq.empty,
        reporters = Seq("console", "html"),
        excludedMutations = Seq.empty,
        thresholdHigh = 80,
        thresholdLow = 60,
        thresholdBreak = 0,
        timeoutMillis = 5000,
        timeoutFactor = 1.5,
        concurrency = None
      )
    )
  }

  test("module entries start from defaults") {
    val cfg = config(
      """config {
        |  defaults { concurrency = 2; thresholdBreak = 50; excludedMutations { "StringLiteral" } }
        |  modules {
        |    ["app-test"] { thresholdBreak = 0; reporters = new Listing { "json" }; timeoutMillis = 100 }
        |    ["add"] { concurrency = null; reporters { "json" }; excludedMutations { "BooleanLiteral" } }
        |  }
        |}""".stripMargin
    )
    val settings = StrykerSettings.forModule("app-test", cfg)
    assertEquals(settings.concurrency, Some(2))
    assertEquals(settings.thresholdBreak, 0)
    assertEquals(settings.reporters, Seq("json"))
    assertEquals(settings.timeoutMillis, 100L)
    assertEquals(settings.excludedMutations, Seq("StringLiteral"))
    val add = StrykerSettings.forModule("add", cfg)
    assertEquals(add.concurrency, None)
    assertEquals(add.thresholdBreak, 50)
    assertEquals(add.reporters, Seq("console", "html", "json"))
    assertEquals(add.excludedMutations, Seq("StringLiteral", "BooleanLiteral"))
  }

  test("unknown reporters and mutations are refused") {
    intercept[Exception](config("""config { defaults { reporters { "pdf" } } }"""))
    intercept[Exception](config("""config { defaults { excludedMutations { "Other" } } }"""))
  }

  test("the worker reads the job file back") {
    val job = StrykerJob(
      projectRoot = "/my project",
      outputDir = "/out",
      modules = Seq(JobModule("a.b", "3.9.0", Seq("/A.scala"), "/classes", Seq("/x.jar"), Seq("-Xmx=\"1\""), Seq.empty)),
      testClasspath = Seq("C:\\test", "/ž.jar"),
      testRunner = Seq.empty,
      testFrameworks = Seq("munit.Framework"),
      testSuites = Seq("a.${B}Suite"),
      javaHome = Some("/jdk"),
      jvmOptions = Seq("-Da=b")
    )
    val settings = StrykerSettings.forModule("app-test", config(""))
    val file = os.temp(StrykerJob.render(job, StrykerJob.stryker4sConfig(settings, "app-test", "scala3")), suffix = ".conf")
    assertEquals(StrykerJob.read(file.toIO), job)
    assertEquals(StrykerJob.read(os.temp(StrykerJob.render(job.copy(javaHome = None), Map.empty)).toIO).javaHome, None)
  }
}
