package ba.sake.deder.pkl

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Pkl
import scala.jdk.CollectionConverters.*

class PklPklConfigSuite extends munit.FunSuite {

  test("defaults leave the plugin disabled with jspecify non-null annotations") {
    val config = PluginConfigEvaluator.evaluate(PluginSchema.file, "", classOf[Pkl]).config
    assertEquals(config.defaults.enabled, false)
    assertEquals(config.defaults.pklVersion, null)
    assertEquals(config.defaults.javaCodegen.nonNullAnnotation, "org.jspecify.annotations.NonNull")
    assertEquals(config.defaults.javaCodegen.sourceModules.asScala.toSeq, Seq.empty)
  }

  test("a module entry starts from the defaults") {
    val config = PluginConfigEvaluator
      .evaluate(
        PluginSchema.file,
        """config {
          |  defaults { javaCodegen { sourceModules { "resources/*.pkl" } } }
          |  modules { ["app"] { enabled = true } }
          |}""".stripMargin,
        classOf[Pkl]
      )
      .config
    assertEquals(config.modules.get("app").enabled, true)
    assertEquals(config.modules.get("app").javaCodegen.sourceModules.asScala.toSeq, Seq("resources/*.pkl"))
    assertEquals(config.defaults.enabled, false)
  }
}
