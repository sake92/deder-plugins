package ba.sake.deder.mima

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Mima

class MimaPklConfigSuite extends munit.FunSuite {

  test("a module override can be written as an amended entry") {
    val config = PluginConfigEvaluator
      .evaluate(PluginSchema.file, """config { modules { ["app"] { enabled = false } } }""", classOf[Mima])
      .config
    assertEquals(config.modules.get("app").enabled, java.lang.Boolean.FALSE)
  }
}

class MimaPklIssueFiltersSuite extends munit.FunSuite {
  test("issue filters can be written as amended entries") {
    val config = PluginConfigEvaluator
      .evaluate(
        PluginSchema.file,
        """config { defaults { backwardIssueFilters { ["1.0.0"] { new { problem = "Problem"; name = "a.*" } } } } }""",
        classOf[Mima]
      )
      .config
    assertEquals(config.defaults.backwardIssueFilters.get("1.0.0").get(0).name, "a.*")
  }
}
