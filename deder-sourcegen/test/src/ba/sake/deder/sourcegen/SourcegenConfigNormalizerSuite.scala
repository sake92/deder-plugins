package ba.sake.deder.sourcegen

import ba.sake.deder.config.DederProject
import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Sourcegen
import ba.sake.deder.sourcegen.munitHelper.FakeDederModule

class SourcegenConfigNormalizerSuite extends munit.FunSuite {

  private def resolve(moduleId: String, pkl: String): ResolvedModuleConfig =
    SourcegenConfigNormalizer.normalize(
      FakeDederModule(moduleId, ".", DederProject.ModuleType.SCALA),
      PluginConfigEvaluator.evaluate(PluginSchema.file, pkl, classOf[Sourcegen]).config
    )

  private val pkl =
    """config {
      |  defaults {
      |    deps { "com.lihaoyi::upickle:4.4.3" }
      |    scalaVersion = "3.6.0"
      |    extra { ["package"] = "com.example"; ["key"] = "default" }
      |  }
      |  modules {
      |    ["app"] {
      |      deps { "com.lihaoyi::os-lib:0.11.4" }
      |      scriptsDir = "custom/gen"
      |      scalaVersion = "3.7.4"
      |      outputSourceSet = "test"
      |      extra { ["package"] = "com.override" }
      |    }
      |    ["replace"] { deps = new Listing {}; extra = new Mapping { ["only"] = "this" } }
      |    ["blank"] { scriptsDir = ""; outputSourceSet = "" }
      |    ["off"] { enabled = false }
      |  }
      |}""".stripMargin

  private val defaults = ResolvedModuleConfig(
    enabled = true,
    deps = Seq("com.lihaoyi::upickle:4.4.3"),
    scriptsDir = "deder/sourcegen",
    scalaVersion = Some("3.6.0"),
    outputSourceSet = "main",
    extra = Map("package" -> "com.example", "key" -> "default")
  )

  test("resolves defaults when the module has no entry") {
    assertEquals(resolve("other", pkl), defaults)
    assertEquals(resolve("other", "").scalaVersion, None)
  }

  test("a module entry starts from defaults, and adds to collections") {
    assertEquals(
      resolve("app", pkl),
      ResolvedModuleConfig(
        enabled = true,
        deps = Seq("com.lihaoyi::upickle:4.4.3", "com.lihaoyi::os-lib:0.11.4"),
        scriptsDir = "custom/gen",
        scalaVersion = Some("3.7.4"),
        outputSourceSet = "test",
        extra = Map("package" -> "com.override", "key" -> "default")
      )
    )
  }

  test("a module entry can replace collections") {
    assertEquals(resolve("replace", pkl), defaults.copy(deps = Seq.empty, extra = Map("only" -> "this")))
  }

  test("blank scriptsDir and outputSourceSet mean the defaults") {
    assertEquals(resolve("blank", pkl), defaults)
  }

  test("disabled module returns enabled = false") {
    assertEquals(resolve("off", pkl), defaults.copy(enabled = false))
  }
}
