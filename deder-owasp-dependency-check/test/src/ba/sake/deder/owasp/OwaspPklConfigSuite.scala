package ba.sake.deder.owasp

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Owasp

class OwaspPklConfigSuite extends munit.FunSuite {

  test("a module override can be written as an amended entry") {
    val config = PluginConfigEvaluator
      .evaluate("OwaspPlugin.pkl", """config { modules { ["app"] { enabled = false } } }""", classOf[Owasp])
      .config
    assertEquals(config.modules.get("app").enabled, java.lang.Boolean.FALSE)
  }
}
