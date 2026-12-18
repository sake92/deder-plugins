package ba.sake.deder.protobuf

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Protobuf

class ProtobufPklConfigSuite extends munit.FunSuite {

  test("a module override can be written as an amended entry") {
    val config = PluginConfigEvaluator
      .evaluate("ProtobufPlugin.pkl", """config { modules { ["app"] { enabled = false } } }""", classOf[Protobuf])
      .config
    assertEquals(config.modules.get("app").enabled, java.lang.Boolean.FALSE)
  }
}
