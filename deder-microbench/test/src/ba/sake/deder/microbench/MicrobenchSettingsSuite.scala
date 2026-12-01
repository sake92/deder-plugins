package ba.sake.deder.microbench

import ba.sake.deder.PluginConfigEvaluators
import ba.sake.deder.plugins.Microbench

class MicrobenchSettingsSuite extends munit.FunSuite {

  private def evaluate(text: String): Microbench.MicrobenchPluginConfig =
    PluginConfigEvaluators.evaluate(getClass.getClassLoader, "MicrobenchPlugin.pkl", text, classOf[Microbench]).config

  test("defaults apply to modules without overrides") {
    val config = evaluate("""config { defaults { jvmOptions { "-Xmx1g" } } }""")
    assertEquals(
      MicrobenchSettings.forModule("other", config),
      MicrobenchSettings(false, "1.0.1", Seq.empty, Seq.empty, Seq("-Xmx1g"), "node", Seq.empty)
    )
  }

  test("module overrides replace defaults field by field") {
    val config = evaluate(
      """config {
        |  defaults { microbenchVersion = "1.1.0"; jvmOptions { "-Xmx1g" }; nodeOptions { "--stack-size=4096" } }
        |  modules {
        |    ["bench"] {
        |      enabled = true
        |      benchmarkClasses { "example.Extra" }
        |      jvmOptions {}
        |      node = "/usr/local/bin/node"
        |    }
        |  }
        |}""".stripMargin
    )
    assertEquals(
      MicrobenchSettings.forModule("bench", config),
      MicrobenchSettings(
        true,
        "1.1.0",
        Seq("example.Extra"),
        Seq.empty,
        Seq.empty,
        "/usr/local/bin/node",
        Seq("--stack-size=4096")
      )
    )
  }

  test("finds the library jar of every platform at the configured version") {
    def cp(jar: String) = Seq(os.root / "cache" / "scala3-library_3-3.9.0.jar", os.root / "cache" / jar)
    assert(MicrobenchSettings.hasLibrary(cp("microbench_3-1.0.1.jar"), "1.0.1"))
    assert(MicrobenchSettings.hasLibrary(cp("microbench_native0.5_3-1.0.1.jar"), "1.0.1"))
    assert(MicrobenchSettings.hasLibrary(cp("microbench_sjs1_3-1.0.1.jar"), "1.0.1"))
    assert(!MicrobenchSettings.hasLibrary(cp("microbench_3-1.0.0.jar"), "1.0.1"))
    assert(!MicrobenchSettings.hasLibrary(cp("microbench-runtime_3-1.0.1.jar"), "1.0.1"))
    assert(!MicrobenchSettings.hasLibrary(cp("microbench_3-1x0x1.jar"), "1.0.1"))
  }
}
