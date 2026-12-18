package ba.sake.deder.sourcegen

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Sourcegen

class SourcegenPklConfigSuite extends munit.FunSuite {

  test("a module override can be written as an amended entry") {
    val config = PluginConfigEvaluator
      .evaluate("SourcegenPlugin.pkl", """config { modules { ["app"] { enabled = false } } }""", classOf[Sourcegen])
      .config
    assertEquals(config.modules.get("app").enabled, java.lang.Boolean.FALSE)
  }
}
