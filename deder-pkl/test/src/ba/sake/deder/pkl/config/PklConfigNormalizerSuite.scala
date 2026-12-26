package ba.sake.deder.pkl.config

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Pkl

class PklConfigNormalizerSuite extends munit.FunSuite {

  private def config(text: String): Pkl.PklPluginConfig =
    PluginConfigEvaluator.evaluate(PluginSchema.file, text, classOf[Pkl]).config

  test("an unconfigured module uses the defaults and the server's Pkl version") {
    val resolved = PklConfigNormalizer.normalize("app", config(""), "9.9.9")
    assertEquals(resolved.enabled, false)
    assertEquals(resolved.pklVersion, "9.9.9")
    assertEquals(resolved.javaCodegen.nonNullAnnotation, Some("org.jspecify.annotations.NonNull"))
    assertEquals(resolved.javaCodegen.paramsAnnotation, None)
  }

  test("module overrides shadow the defaults") {
    val resolved = PklConfigNormalizer.normalize(
      "app",
      config("""config {
               |  defaults { enabled = true; pklVersion = "0.30.0" }
               |  modules { ["app"] { enabled = false; pklVersion = "0.31.0" } }
               |}""".stripMargin),
      "9.9.9"
    )
    assertEquals(resolved.enabled, false)
    assertEquals(resolved.pklVersion, "0.31.0")
  }

  test("javaCodegen options set in a module override shadow the defaults one by one") {
    val resolved = PklConfigNormalizer.normalize(
      "app",
      config("""config {
               |  defaults {
               |    javaCodegen { sourceModules { "a/*.pkl" }; generateGetters = true; jvmArgs { "-Xmx1g" } }
               |  }
               |  modules {
               |    ["app"] { javaCodegen { sourceModules = new Listing { "b/*.pkl" }; nonNullAnnotation = "" } }
               |  }
               |}""".stripMargin),
      "9.9.9"
    )
    assertEquals(resolved.javaCodegen.sourceModules, Seq("b/*.pkl"))
    assertEquals(resolved.javaCodegen.nonNullAnnotation, None)
    assertEquals(resolved.javaCodegen.generateGetters, true)
    assertEquals(resolved.javaCodegen.jvmArgs, Seq("-Xmx1g"))
  }

  test("blank values count as unset and renames are sorted") {
    val resolved = PklConfigNormalizer.normalize(
      "app",
      config("""config { defaults {
               |  pklVersion = "  "
               |  javaCodegen {
               |    nonNullAnnotation = null
               |    sourceModules { " "; "x.pkl" }
               |    renames { ["z"] = "zz"; ["a"] = "aa" }
               |  }
               |} }""".stripMargin),
      "9.9.9"
    )
    assertEquals(resolved.pklVersion, "9.9.9")
    assertEquals(resolved.javaCodegen.nonNullAnnotation, None)
    assertEquals(resolved.javaCodegen.sourceModules, Seq("x.pkl"))
    assertEquals(resolved.javaCodegen.renames, Seq("a" -> "aa", "z" -> "zz"))
  }

  test("the server's Pkl version is read from the shared Pkl classes") {
    assert(PklConfigNormalizer.serverPklVersion.matches("""\d+\.\d+\.\d+.*"""), PklConfigNormalizer.serverPklVersion)
  }
}
