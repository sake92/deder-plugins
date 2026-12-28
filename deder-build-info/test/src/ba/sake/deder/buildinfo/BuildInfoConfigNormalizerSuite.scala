package ba.sake.deder.buildinfo

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Buildinfo
import munit.FunSuite

class BuildInfoConfigNormalizerSuite extends FunSuite {

  private def resolve(pkl: String, scalaVersion: Option[String] = None): ResolvedBuildInfoConfig =
    BuildInfoConfigNormalizer.normalize(
      moduleId = "my-module",
      moduleType = "SCALA",
      scalaVersion = scalaVersion,
      config = PluginConfigEvaluator.evaluate(PluginSchema.file, pkl, classOf[Buildinfo]).config
    )

  test("defaults resolve to expected values") {
    assertEquals(resolve(""), ResolvedBuildInfoConfig(false, None, "BuildInfo", false, false, Map.empty, None))
  }

  test("packageName resolves to Some when set") {
    val resolved = resolve("""config { defaults { enabled = true; packageName = "com.example" } }""", Some("3.7.4"))
    assertEquals(resolved.enabled, true)
    assertEquals(resolved.packageName, Some("com.example"))
    assertEquals(resolved.scalaVersion, Some("3.7.4"))
    assertEquals(resolve("""config { modules { ["my-module"] { packageName = " " } } }""").packageName, None)
  }

  test("module settings win over defaults, the others are inherited") {
    val resolved = resolve(
      """config {
        |  defaults { enabled = true; packageName = "com.example"; includeTimestamp = true }
        |  modules {
        |    ["my-module"] { packageName = "com.override"; objectName = "MyBuildInfo"; includeGitHash = true }
        |  }
        |}""".stripMargin
    )
    assertEquals(
      resolved,
      ResolvedBuildInfoConfig(true, Some("com.override"), "MyBuildInfo", true, true, Map.empty, None)
    )
  }

  test("disabled module resolves enabled=false") {
    val resolved = resolve("""config { defaults { enabled = true }; modules { ["my-module"] { enabled = false } } }""")
    assertEquals(resolved.enabled, false)
  }

  test("extra values of a module are added to the defaults, or replace them with new Mapping") {
    def extra(module: String) = resolve(
      s"""config {
         |  defaults { extra { ["a"] = "default"; ["b"] = "default" } }
         |  modules { ["my-module"] { $module } }
         |}""".stripMargin
    ).extra
    assertEquals(extra("""extra { ["b"] = "module"; ["c"] = "module" }"""), Map("a" -> "default", "b" -> "module", "c" -> "module"))
    assertEquals(extra("""extra = new Mapping { ["c"] = "module" }"""), Map("c" -> "module"))
  }
}
