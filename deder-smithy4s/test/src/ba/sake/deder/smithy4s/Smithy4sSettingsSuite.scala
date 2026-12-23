package ba.sake.deder.smithy4s

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Smithy4s

class Smithy4sSettingsSuite extends munit.FunSuite {

  private def config(text: String) =
    PluginConfigEvaluator.evaluate("Smithy4sPlugin.pkl", text, classOf[Smithy4s]).config

  test("defaults") {
    val settings = Smithy4sSettings.resolve("api", Seq("src"), config(""))
    assertEquals(
      settings,
      Smithy4sSettings(
        enabled = true,
        smithy4sVersion = "0.19.14",
        inputDirs = Seq("smithy"),
        smithyDeps = Seq.empty,
        generateOpenApi = true,
        smithyLibrary = true,
        smithyBuild = None,
        transformers = Seq.empty,
        extraArgs = Seq.empty
      )
    )
  }

  test("modules with the Maven layout read src/main/smithy or src/test/smithy") {
    assertEquals(Smithy4sSettings.defaultInputDir(Seq("src/main/scala")), "src/main/smithy")
    assertEquals(Smithy4sSettings.defaultInputDir(Seq("src/test/scala", "src/test/java")), "src/test/smithy")
    assertEquals(Smithy4sSettings.defaultInputDir(Seq("src")), "smithy")
    assertEquals(Smithy4sSettings.defaultInputDir(Seq.empty), "smithy")
  }

  test("a module override replaces the defaults, other modules keep them") {
    val cfg = config(
      """config {
        |  defaults {
        |    smithyDeps { "com.disneystreaming.smithy:aws-dynamodb-spec:2023.09.22" }
        |    generateOpenApi = false
        |  }
        |  modules {
        |    ["api"] {
        |      inputDirs = new Listing { "specs"; "more-specs" }
        |      smithyDeps = new Listing {}
        |      generateOpenApi = true
        |      smithyBuild = "smithy-build.json"
        |    }
        |  }
        |}""".stripMargin
    )
    val api = Smithy4sSettings.resolve("api", Seq("src"), cfg)
    assertEquals(api.inputDirs, Seq("specs", "more-specs"))
    assertEquals(api.smithyDeps, Seq.empty)
    assertEquals(api.generateOpenApi, true)
    assertEquals(api.smithyBuild, Some("smithy-build.json"))
    val other = Smithy4sSettings.resolve("other", Seq("src"), cfg)
    assertEquals(other.inputDirs, Seq("smithy"))
    assertEquals(other.smithyDeps, Seq("com.disneystreaming.smithy:aws-dynamodb-spec:2023.09.22"))
    assertEquals(other.generateOpenApi, false)
    assertEquals(other.smithyBuild, None)
  }

  test("a module can be disabled") {
    val cfg = config("""config { modules { ["api"] { enabled = false } } }""")
    assertEquals(Smithy4sSettings.resolve("api", Seq("src"), cfg).enabled, false)
    assertEquals(Smithy4sSettings.resolve("other", Seq("src"), cfg).enabled, true)
  }
}
