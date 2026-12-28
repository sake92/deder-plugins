package ba.sake.deder.header

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Header

class HeaderTasksSuite extends munit.FunSuite {

  private def config(pkl: String) = PluginConfigEvaluator.evaluate(PluginSchema.file, pkl, classOf[Header]).config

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

  tmp.test("fails for files that are not UTF-8, instead of changing their characters") { root =>
    val latin1 = root / "Latin1.java"
    os.write(latin1, "class Latin1 { String s = \"\u00e9\"; }\n".getBytes("ISO-8859-1"))
    val utf8 = root / "Utf8.java"
    os.write(utf8, "class Utf8 { String s = \"\u00e9\"; }\n")
    val error = intercept[RuntimeException](
      HeaderTasks.changes("app", root, Seq(latin1, utf8), config("""config { defaults { text = "T" } }"""))
    )
    assert(error.getMessage.contains("Latin1.java"), error.getMessage)
    assert(!error.getMessage.contains("Utf8.java"), error.getMessage)

    val excluding = config("""config { defaults { text = "T"; excludes { "Latin1.java" } } }""")
    assertEquals(HeaderTasks.changes("app", root, Seq(latin1, utf8), excluding).get.map(_.file), Seq(utf8))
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
