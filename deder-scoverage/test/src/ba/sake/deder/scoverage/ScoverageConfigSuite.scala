package ba.sake.deder.scoverage

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Scoverage

class ScoverageConfigSuite extends munit.FunSuite {

  private def config(text: String): Scoverage.ScoveragePluginConfig =
    PluginConfigEvaluator.evaluate("ScoveragePlugin.pkl", text, classOf[Scoverage]).config

  test("defaults apply to modules without an override") {
    val resolved = ScoverageConfigNormalizer.normalize("app", config(""))
    assertEquals(resolved, ResolvedScoverageConfig(true, "2.5.2", Seq.empty, Seq.empty, 0.0, 0.0))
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

  test("minimums must be percentages") {
    intercept[Exception](config("config { defaults { minimumStatementCoverage = 101 } }"))
  }
}
