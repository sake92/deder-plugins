package ba.sake.deder.jacoco

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Jacoco

class JacocoConfigSuite extends munit.FunSuite {

  private def config(text: String): Jacoco.JacocoPluginConfig =
    PluginConfigEvaluator.evaluate("JacocoPlugin.pkl", text, classOf[Jacoco]).config

  test("defaults apply to modules without an override") {
    assertEquals(
      JacocoConfigNormalizer.normalize("app", config("")),
      ResolvedJacocoConfig(true, Seq.empty, Seq.empty, 0.0, 0.0, 0.0)
    )
  }

  test("module overrides shadow defaults, unset fields keep them") {
    val cfg = config(
      """config {
        |  defaults { excludes { "a.generated.*" }; minimumLineCoverage = 80 }
        |  modules { ["app"] { enabled = false; minimumBranchCoverage = 50.5 } }
        |}""".stripMargin
    )
    val app = JacocoConfigNormalizer.normalize("app", cfg)
    assertEquals(app, ResolvedJacocoConfig(false, Seq.empty, Seq("a.generated.*"), 80.0, 50.5, 0.0))
    assertEquals(JacocoConfigNormalizer.normalize("other", cfg).enabled, true)
  }

  test("minimums must be percentages") {
    intercept[Exception](config("config { defaults { minimumLineCoverage = -1 } }"))
  }
}
