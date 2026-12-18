package ba.sake.deder.buildinfo

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Buildinfo

class BuildinfoPklConfigSuite extends munit.FunSuite {

  test("a module override can be written as an amended entry") {
    val config = PluginConfigEvaluator
      .evaluate("BuildInfoPlugin.pkl", """config { modules { ["app"] { enabled = false } } }""", classOf[Buildinfo])
      .config
    assertEquals(config.modules.get("app").enabled, java.lang.Boolean.FALSE)
  }
}
