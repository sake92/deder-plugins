package ba.sake.deder.japicmp

import ba.sake.deder.plugin.{ArtifactCoordinates, PluginConfigEvaluator}
import ba.sake.deder.plugins.Japicmp

class JapicmpSettingsSuite extends munit.FunSuite {

  private def settings(moduleId: String, text: String): JapicmpSettings =
    JapicmpSettings.resolve(
      moduleId,
      PluginConfigEvaluator.evaluate(PluginSchema.file, text, classOf[Japicmp]).config
    )

  private val lib = Some(ArtifactCoordinates("com.example", "lib", "2.0.0-SNAPSHOT"))

  test("modules without an old version are not compared") {
    val defaults = settings("lib", "")
    assert(defaults.comparison(lib).left.exists(_.contains("--old-version")))
    assertEquals(
      defaults.withArgs(JapicmpArgs(oldVersion = Some("1.0.0"))).comparison(lib),
      Right(Comparison(Seq("com.example:lib:1.0.0"), None))
    )
  }

  test("a module entry starts from defaults") {
    val text =
      """config {
        |  defaults { oldVersion = "1.0.0"; excludes { "a.internal" } }
        |  modules {
        |    ["core"] { excludes { "a.*.internal" }; accessModifier = "public" }
        |    ["off"] { enabled = false }
        |  }
        |}""".stripMargin
    val core = settings("core", text)
    assertEquals(core.oldVersion, Some("1.0.0"))
    assertEquals(core.excludes, Seq("a.internal", "a.*.internal"))
    assertEquals(core.accessModifier, "public")
    assertEquals(settings("other", text).accessModifier, "protected")
    assert(settings("off", text).comparison(lib).isLeft)
  }

  test("unpublished modules are compared only with oldArtifacts") {
    assert(settings("lib", """config { defaults { oldVersion = "1.0.0" } }""").comparison(None).isLeft)
    val shim = settings("shim", """config { modules { ["shim"] { oldArtifacts { "a:b:1"; "a:c:1" } } } }""")
      .withArgs(JapicmpArgs(oldVersion = Some("9.9.9")))
    assertEquals(shim.comparison(None), Right(Comparison(Seq("a:b:1", "a:c:1"), None)))
  }

  test("arguments override the config") {
    val args = JapicmpArgs.parse(Seq("--old-version", "1.1.0", "--new-version=1.2.0"))
    val both = settings("lib", """config { defaults { oldVersion = "1.0.0" } }""").withArgs(args)
    assertEquals(both.comparison(lib), Right(Comparison(Seq("com.example:lib:1.1.0"), Some("com.example:lib:1.2.0"))))
    for wrong <- Seq(Seq("1.0.0"), Seq("--old-version"), Seq("--old-version", "--new-version")) do
      intercept[IllegalArgumentException](JapicmpArgs.parse(wrong))
  }
}
