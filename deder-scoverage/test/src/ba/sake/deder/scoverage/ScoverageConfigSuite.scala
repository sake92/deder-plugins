package ba.sake.deder.scoverage

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Scoverage

class ScoverageConfigSuite extends munit.FunSuite {

  private def config(text: String): Scoverage.ScoveragePluginConfig =
    PluginConfigEvaluator.evaluate(PluginSchema.file, text, classOf[Scoverage]).config

  test("defaults apply to modules without an override") {
    val resolved = ScoverageConfigNormalizer.normalize("app", config(""))
    assertEquals(resolved, ResolvedScoverageConfig(true, "2.5.3", Seq.empty, Seq.empty, 0.0, 0.0))
  }

  test("module overrides shadow defaults, unset fields keep them") {
    val cfg = config(
      """config {
        |  defaults { excludedPackages { "a\\..*" }; minimumStatementCoverage = 80 }
        |  modules { ["app"] { enabled = false; minimumBranchCoverage = 50.5 } }
        |}""".stripMargin
    )
    val app = ScoverageConfigNormalizer.normalize("app", cfg)
    assertEquals(app.enabled, false)
    assertEquals(app.excludedPackages, Seq("a\\..*"))
    assertEquals(app.minimumStatementCoverage, 80.0)
    assertEquals(app.minimumBranchCoverage, 50.5)
    assertEquals(ScoverageConfigNormalizer.normalize("other", cfg).enabled, true)
  }

  test("compile settings change with the exclusions, but not with the minimums") {
    def settings(defaults: String) =
      ScoverageTasks.compileSettings(ScoverageConfigNormalizer.normalize("app", config(s"config { defaults { $defaults } }")))
    val plain = settings("")
    assertNotEquals(settings("""excludedPackages { "a.*" }"""), plain)
    assertNotEquals(settings("""excludedFiles { "a.*" }"""), plain)
    assertEquals(settings("minimumStatementCoverage = 80"), plain)
  }

  test("minimums must be percentages") {
    intercept[Exception](config("config { defaults { minimumStatementCoverage = 101 } }"))
  }
}
