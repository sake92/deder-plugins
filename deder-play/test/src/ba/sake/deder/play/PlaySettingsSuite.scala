package ba.sake.deder.play

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Play

class PlaySettingsSuite extends munit.FunSuite {

  private def config(text: String) =
    PluginConfigEvaluator.evaluate(PluginSchema.file, text, classOf[Play]).config

  test("defaults match Play's sbt plugin") {
    assertEquals(
      PlaySettings.resolve("web", config("")),
      PlaySettings(
        enabled = true,
        playVersion = "3.0.12",
        routesDirs = Seq("conf"),
        routesImports = Seq("controllers.Assets.Asset"),
        reverseRouter = true,
        jsReverseRouter = true,
        namespaceReverseRouter = false,
        assetsDirs = Seq("public")
      )
    )
  }

  test("a module override replaces the defaults, other modules keep them") {
    val cfg = config(
      """config {
        |  defaults { routesImports { "models.Id" } }
        |  modules {
        |    ["api"] {
        |      playVersion = "3.0.1"
        |      routesImports = new Listing { "play.libs.F" }
        |      reverseRouter = false
        |      assetsDirs = new Listing {}
        |    }
        |    ["off"] { enabled = false }
        |  }
        |}
        |""".stripMargin
    )
    val api = PlaySettings.resolve("api", cfg)
    assertEquals(api.playVersion, "3.0.1")
    assertEquals(api.routesImports, Seq("play.libs.F"))
    assertEquals(api.assetsDirs, Seq.empty)
    assert(!api.reverseRouter)
    assert(api.jsReverseRouter)
    assertEquals(PlaySettings.resolve("web", cfg).routesImports, Seq("controllers.Assets.Asset", "models.Id"))
    assert(!PlaySettings.resolve("off", cfg).enabled)
  }
}
