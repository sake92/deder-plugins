package ba.sake.deder.flyway

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Flyway

class FlywayPklConfigSuite extends munit.FunSuite {

  test("a module override can be written as an amended entry") {
    val config = PluginConfigEvaluator
      .evaluate("FlywayPlugin.pkl", """config { modules { ["app"] { enabled = false } } }""", classOf[Flyway])
      .config
    assertEquals(config.modules.get("app").enabled, java.lang.Boolean.FALSE)
  }
}
