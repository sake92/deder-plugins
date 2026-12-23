package ba.sake.deder.header

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Header

class HeaderTasksSuite extends munit.FunSuite {

  private def config(pkl: String) = PluginConfigEvaluator.evaluate("HeaderPlugin.pkl", pkl, classOf[Header]).config

  private val tmp = FunFixture[os.Path](_ => os.temp.dir(prefix = "deder-header"), os.remove.all(_))

  tmp.test("lists files without the header, skipping excludes") { root =>
    val withHeader = root / "src" / "A.scala"
    val without = root / "src" / "B.scala"
    val excluded = root / "src" / "gen" / "C.scala"
    os.write(withHeader, "// Proprietary\n\nobject A\n", createFolders = true)
    os.write(without, "object B\n", createFolders = true)
    os.write(excluded, "object C\n", createFolders = true)

    val cfg =
      config("""config { defaults { text = "Proprietary"; commentStyle = "line"; excludes { "src/gen/**" } } }""")
    val changes = HeaderTasks.changes("app", root, Seq(withHeader, without, excluded), cfg).get
    assertEquals(changes, Seq(HeaderTasks.Change(without, "// Proprietary\n\nobject B\n")))
  }

  tmp.test("disabled module") { root =>
    val cfg = config("""config { defaults { enabled = false } }""")
    assertEquals(HeaderTasks.changes("app", root, Seq.empty, cfg), None)
  }

  tmp.test("config errors name the module") { root =>
    val error = intercept[IllegalArgumentException](HeaderTasks.changes("app", root, Seq.empty, config("")))
    assertEquals(error.getMessage, "Header plugin config for module app: set license or text")
  }
}
