package ba.sake.deder.missinglink

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Missinglink

class MissinglinkConfigSuite extends munit.FunSuite {

  private def resolve(pkl: String, moduleId: String) = MissinglinkConfigNormalizer
    .normalize(moduleId, PluginConfigEvaluator.evaluate("MissinglinkPlugin.pkl", pkl, classOf[Missinglink]).config)

  test("defaults") {
    val resolved = resolve("", "app")
    assertEquals(resolved.enabled, true)
    assertEquals(resolved.failOnConflicts, true)
    assertEquals(resolved.scanDependencies, false)
    assertEquals(resolved.ignoreSourcePackages, Nil)
    assertEquals(resolved.validationErrors("app"), Nil)
  }

  test("module overrides shadow defaults") {
    val pkl =
      """config {
        |  defaults {
        |    ignoreSourcePackages { new { name = "a.internal" } }
        |    excludedDependencies { new { organization = "com.google.guava"; name = "guava" } }
        |  }
        |  modules {
        |    ["app"] {
        |      failOnConflicts = false
        |      ignoreSourcePackages = new Listing { new PackageFilter { name = "b"; subpackages = false } }
        |    }
        |  }
        |}""".stripMargin
    val app = resolve(pkl, "app")
    assertEquals(app.failOnConflicts, false)
    assertEquals(app.ignoreSourcePackages, Seq(PackageFilterSpec("b", subpackages = false)))
    assertEquals(app.excludedDependencies, Seq(DependencyFilterSpec("com.google.guava", "guava")))
    val other = resolve(pkl, "other")
    assertEquals(other.failOnConflicts, true)
    assertEquals(other.ignoreSourcePackages, Seq(PackageFilterSpec("a.internal", subpackages = true)))
  }

  test("ignore and target filters on the same side cannot be combined") {
    val pkl =
      """config { modules { ["app"] {
        |  ignoreSourcePackages = new Listing { new PackageFilter { name = "a" } }
        |  targetSourcePackages = new Listing { new PackageFilter { name = "b" } }
        |} } }""".stripMargin
    assertEquals(resolve(pkl, "app").validationErrors("app").size, 1)
    assertEquals(resolve(pkl, "other").validationErrors("other"), Nil)
  }
}
