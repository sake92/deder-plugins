package ba.sake.deder.openapi4s

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Openapi4s

class Openapi4sConfigSuite extends munit.FunSuite {

  test("a module override can be written as an amended entry") {
    val config = PluginConfigEvaluator
      .evaluate(
        "Openapi4sPlugin.pkl",
        """config { modules { ["server"] { framework = "http4s" } } }""",
        classOf[Openapi4s]
      )
      .config
    assertEquals(config.modules.get("server").framework, "http4s")
  }

  test("extraArgs come from defaults, and a module override replaces them") {
    val config = PluginConfigEvaluator
      .evaluate(
        "Openapi4sPlugin.pkl",
        """config {
          |  defaults { extraArgs { "--enumFallback" } }
          |  modules { ["server"] { extraArgs = new Listing { "--foo"; "bar" } } }
          |}""".stripMargin,
        classOf[Openapi4s]
      )
      .config
    assertEquals(Openapi4sGenerationTask.settingsFor("client", config).extraArgs, Seq("--enumFallback"))
    assertEquals(Openapi4sGenerationTask.settingsFor("server", config).extraArgs, Seq("--foo", "bar"))
  }
}
