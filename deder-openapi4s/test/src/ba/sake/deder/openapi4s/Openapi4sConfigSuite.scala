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
}
