package ba.sake.deder.packager

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Packager

class PackagerConfigSuite extends munit.FunSuite {

  private def config(text: String): Packager.PackagerPluginConfig =
    PluginConfigEvaluator.evaluate("PackagerPlugin.pkl", text, classOf[Packager]).config

  test("unset fields fall back to the module's own values") {
    assertEquals(
      PackagerConfigNormalizer.normalize("app", config("")),
      ResolvedPackagerConfig(None, None, None, Seq.empty, Seq.empty)
    )
  }

  test("module overrides shadow defaults") {
    val cfg = config(
      """config {
        |  defaults { jvmOptions { "-Xmx1g" }; mappings { ["conf/a.conf"] = "conf/a.conf" } }
        |  modules { ["app"] { name = "myapp"; version = "1.2.3"; mainClass = "a.Main"; jvmOptions = new Listing { "-Xss2m" } } }
        |}""".stripMargin
    )
    assertEquals(
      PackagerConfigNormalizer.normalize("app", cfg),
      ResolvedPackagerConfig(Some("myapp"), Some("1.2.3"), Some("a.Main"), Seq("-Xss2m"), Seq("conf/a.conf" -> "conf/a.conf"))
    )
    assertEquals(PackagerConfigNormalizer.normalize("other", cfg).jvmOptions, Seq("-Xmx1g"))
  }
}
