package ba.sake.deder.mdoc

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Mdoc

class MdocConfigSuite extends munit.FunSuite {

  private def config(text: String): Mdoc.MdocPluginConfig =
    PluginConfigEvaluator.evaluate(PluginSchema.file, text, classOf[Mdoc]).config

  test("defaults apply to modules without an override") {
    assertEquals(
      MdocConfigNormalizer.normalize("docs", config("")),
      ResolvedMdocConfig(false, "2.10.0", "docs", None, Map.empty, Seq.empty, Seq.empty, Seq.empty)
    )
  }

  test("module overrides shadow scalar defaults and add to collections") {
    val cfg = config(
      """config {
        |  defaults {
        |    variables { ["VERSION"] = "1.0"; ["ORG"] = "ba.sake" }
        |    scalacOptions { "-deprecation" }
        |    extraArgs { "--check-link-hygiene" }
        |  }
        |  modules {
        |    ["docs"] {
        |      enabled = true
        |      input = "docs/README.md"
        |      output = "README.md"
        |      variables { ["VERSION"] = "2.0" }
        |      scalacOptions { "-feature" }
        |      jvmOptions { "-Xmx1g" }
        |    }
        |  }
        |}""".stripMargin
    )
    val docs = MdocConfigNormalizer.normalize("docs", cfg)
    assertEquals(docs.enabled, true)
    assertEquals(docs.input, "docs/README.md")
    assertEquals(docs.output, Some("README.md"))
    assertEquals(docs.variables, Map("VERSION" -> "2.0", "ORG" -> "ba.sake"))
    assertEquals(docs.scalacOptions, Seq("-deprecation", "-feature"))
    assertEquals(docs.jvmOptions, Seq("-Xmx1g"))
    assertEquals(docs.extraArgs, Seq("--check-link-hygiene"))
    val other = MdocConfigNormalizer.normalize("other", cfg)
    assertEquals((other.enabled, other.output, other.variables("VERSION")), (false, None, "1.0"))
  }

  test("a module can replace the collections of defaults") {
    val cfg = config(
      """config {
        |  defaults { variables { ["ORG"] = "ba.sake" }; scalacOptions { "-deprecation" } }
        |  modules { ["docs"] { variables = new Mapping {}; scalacOptions = new Listing { "-feature" } } }
        |}""".stripMargin
    )
    val docs = MdocConfigNormalizer.normalize("docs", cfg)
    assertEquals(docs.variables, Map.empty)
    assertEquals(docs.scalacOptions, Seq("-feature"))
  }

  test("empty paths are rejected") {
    intercept[Exception](config("""config { defaults { input = "" } }"""))
  }
}
