package ba.sake.deder.jmh

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Jmh

class JmhSettingsSuite extends munit.FunSuite {
  test("module entries start from defaults") {
    val pkl =
      """config {
        |  defaults { jvmOptions { "-Xmx1g" } }
        |  modules {
        |    ["bench"] { enabled = true; jvmOptions { "-Xss2m" } }
        |    ["replace"] { jmhVersion = "1.36"; jvmOptions = new Listing {} }
        |  }
        |}""".stripMargin
    val config = PluginConfigEvaluator.evaluate(PluginSchema.file, pkl, classOf[Jmh]).config
    assertEquals(JmhSettings.forModule("bench", config), JmhSettings(true, "1.37", Seq("-Xmx1g", "-Xss2m")))
    assertEquals(JmhSettings.forModule("replace", config), JmhSettings(false, "1.36", Seq.empty))
    assertEquals(JmhSettings.forModule("other", config), JmhSettings(false, "1.37", Seq("-Xmx1g")))
  }
}
