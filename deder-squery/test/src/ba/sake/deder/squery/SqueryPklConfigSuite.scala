package ba.sake.deder.squery

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Squery

class SqueryPklConfigSuite extends munit.FunSuite {

  test("a module override can be written as an amended entry") {
    val config = PluginConfigEvaluator
      .evaluate("SqueryPlugin.pkl", """config { modules { ["app"] { enabled = false } } }""", classOf[Squery])
      .config
    assertEquals(config.modules.get("app").enabled, java.lang.Boolean.FALSE)
  }
}
