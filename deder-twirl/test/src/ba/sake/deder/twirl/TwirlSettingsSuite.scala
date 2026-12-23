package ba.sake.deder.twirl

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Twirl

class TwirlSettingsSuite extends munit.FunSuite {

  private def config(text: String) =
    PluginConfigEvaluator.evaluate("TwirlPlugin.pkl", text, classOf[Twirl]).config

  test("defaults") {
    assertEquals(
      TwirlSettings.resolve("web", Seq("src"), config("")),
      TwirlSettings(
        enabled = true,
        twirlVersion = "2.0.9",
        inputDirs = Seq("twirl"),
        imports = Seq.empty,
        formats = TwirlSettings.defaultFormats,
        constructorAnnotations = Seq.empty
      )
    )
  }

  test("modules with the Maven layout read src/main/twirl or src/test/twirl") {
    assertEquals(TwirlSettings.defaultInputDir(Seq("src/main/scala")), "src/main/twirl")
    assertEquals(TwirlSettings.defaultInputDir(Seq("src/test/scala")), "src/test/twirl")
    assertEquals(TwirlSettings.defaultInputDir(Seq("src")), "twirl")
    assertEquals(TwirlSettings.defaultInputDir(Seq.empty), "twirl")
  }

  test("formats extend and replace the defaults") {
    val settings = TwirlSettings.resolve(
      "web",
      Seq("src"),
      config("""config { defaults { formats { ["csv"] = "my.CsvFormat"; ["txt"] = "my.TxtFormat" } } }""")
    )
    assertEquals(settings.formats("csv"), "my.CsvFormat")
    assertEquals(settings.formats("txt"), "my.TxtFormat")
    assertEquals(settings.formats("html"), "play.twirl.api.HtmlFormat")
  }

  test("a module override replaces the defaults, other modules keep them") {
    val cfg = config(
      """config {
        |  defaults {
        |    imports { "models._" }
        |  }
        |  modules {
        |    ["play-app"] {
        |      inputDirs = new Listing { "app" }
        |      imports = new Listing { "controllers._" }
        |      constructorAnnotations = new Listing { "@javax.inject.Inject()" }
        |    }
        |    ["off"] { enabled = false }
        |    ["old"] { twirlVersion = "2.0.1" }
        |  }
        |}
        |""".stripMargin
    )
    val play = TwirlSettings.resolve("play-app", Seq("app"), cfg)
    assertEquals(play.inputDirs, Seq("app"))
    assertEquals(play.imports, Seq("controllers._"))
    assertEquals(play.constructorAnnotations, Seq("@javax.inject.Inject()"))
    val other = TwirlSettings.resolve("other", Seq("src"), cfg)
    assertEquals(other.imports, Seq("models._"))
    assertEquals(other.inputDirs, Seq("twirl"))
    assert(!TwirlSettings.resolve("off", Seq("src"), cfg).enabled)
    assertEquals(TwirlSettings.resolve("old", Seq("src"), cfg).twirlVersion, "2.0.1")
  }
}
