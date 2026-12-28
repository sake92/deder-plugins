package ba.sake.deder.javaformat

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Javaformat

class JavaFormatSettingsSuite extends munit.FunSuite {

  private def resolve(pkl: String, moduleId: String = "app"): JavaFormatSettings =
    JavaFormatSettings.resolve(
      moduleId,
      PluginConfigEvaluator.evaluate(PluginSchema.file, pkl, classOf[Javaformat]).config
    )

  test("defaults") {
    assertEquals(
      resolve(""),
      JavaFormatSettings(true, Formatter.Google, Formatter.Google.defaultVersion, Seq.empty, Seq.empty)
    )
  }

  test("the style picks the formatter, its default version and its option") {
    val aosp = resolve("""config { defaults { style = "aosp" } }""")
    assertEquals((aosp.formatter, aosp.options), (Formatter.Google, Seq("--aosp")))
    val palantir = resolve("""config { defaults { style = "palantir" } }""")
    assertEquals((palantir.formatter, palantir.options), (Formatter.Palantir, Seq("--palantir")))
    assertEquals(palantir.dependency, s"${Formatter.Palantir.artifact}:${Formatter.Palantir.defaultVersion}")
  }

  test("a module entry starts from defaults") {
    val pkl =
      """config {
        |  defaults { style = "aosp"; formatterVersion = "1.28.0"; options { "--skip-sorting-imports" }; excludes { "gen/**" } }
        |  modules { ["app"] { importsOnly = true; excludes { "vendor/**" } }; ["off"] { enabled = false } }
        |}""".stripMargin
    val app = resolve(pkl)
    assertEquals(app.version, "1.28.0")
    assertEquals(app.options, Seq("--aosp", "--fix-imports-only", "--skip-sorting-imports"))
    assertEquals(app.excludes, Seq("gen/**", "vendor/**"))
    assertEquals(resolve(pkl, "other").options, Seq("--aosp", "--skip-sorting-imports"))
    assertEquals(resolve(pkl, "off").enabled, false)
  }

  test("options that the plugin sets, or that are file names, are errors") {
    for option <- Seq("--replace", "-n", "--lines=1:2", "--aosp", "Main.java", "@files", "-") do {
      val error = intercept[IllegalArgumentException](resolve(s"""config { defaults { options { "$option" } } }"""))
      assert(error.getMessage.contains("module app") && error.getMessage.contains(option), error.getMessage)
    }
  }

  test("selects Java files that are not excluded") {
    val root = os.temp.dir(prefix = "deder-java-format")
    try {
      val files = Seq("src/B.java", "src/A.java", "src/C.scala", "src/gen/D.java").map(f => root / os.SubPath(f))
      files.foreach(os.write(_, "", createFolders = true))
      val settings = resolve("""config { defaults { excludes { "src/gen/**" } } }""")
      assertEquals(settings.select(files :+ root / "src/Deleted.java", root), Seq(files(1), files(0)))
    } finally os.remove.all(root)
  }
}
