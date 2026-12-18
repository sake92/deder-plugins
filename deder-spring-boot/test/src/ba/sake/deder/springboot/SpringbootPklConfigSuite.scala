package ba.sake.deder.springboot

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Springboot

class SpringbootPklConfigSuite extends munit.FunSuite {

  test("a module override can be written as an amended entry") {
    val config = PluginConfigEvaluator
      .evaluate("SpringBootPlugin.pkl", """config { modules { ["app"] { enabled = false } } }""", classOf[Springboot])
      .config
    assertEquals(config.modules.get("app").enabled, java.lang.Boolean.FALSE)
  }
}
