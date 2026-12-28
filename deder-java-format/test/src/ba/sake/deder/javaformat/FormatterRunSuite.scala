package ba.sake.deder.javaformat

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Javaformat

/** Runs the real formatters, which are test dependencies. */
class FormatterRunSuite extends munit.FunSuite {

  private val classpath = sys.props("java.class.path").split(java.io.File.pathSeparator).toSeq.map(os.Path(_, os.pwd))

  private val unformatted = "import java.util.Map;\nimport java.util.List;\nclass A{List<String> é;}\n"
  private val formatted2 = "import java.util.List;\n\nclass A {\n  List<String> é;\n}\n"
  private val formatted4 = formatted2.replace("  List", "    List")

  private val project = FunFixture[os.Path](_ => os.temp.dir(prefix = "deder java format"), os.remove.all(_))

  private def formatter(root: os.Path, config: String = "") = {
    val pkl = s"config { defaults { $config } }"
    val settings = JavaFormatSettings.resolve(
      "app",
      PluginConfigEvaluator.evaluate(PluginSchema.file, pkl, classOf[Javaformat]).config
    )
    FormatterRun(settings, classpath, root, root / "out")
  }

  for (style, expected) <- Seq("google" -> formatted2, "aosp" -> formatted4, "palantir" -> formatted4) do
    project.test(s"$style: check lists the files that format changes") { root =>
      val plain = root / "src" / "A.java"
      val spaces = root / "src" / "with space" / "Ä.java"
      val good = root / "src" / "Good.java"
      os.write(plain, unformatted, createFolders = true)
      os.write(spaces, unformatted, createFolders = true)
      os.write(good, "class Good {}\n")
      val files = Seq(plain, spaces, good)
      val run = formatter(root, s"""style = "$style"""")

      assertEquals(run.check(files).toSet, Set(plain, spaces))
      assertEquals(os.read(plain), unformatted)
      assertEquals(run.format(files), Seq(plain, spaces))
      assertEquals(os.read(plain), expected)
      assertEquals(os.read(spaces), expected)
      assertEquals(run.check(files), Seq.empty)
      assertEquals(run.format(files), Seq.empty)
    }

  project.test("importsOnly leaves the rest of the code") { root =>
    val file = root / "A.java"
    os.write(file, unformatted)
    formatter(root, "importsOnly = true").format(Seq(file))
    assertEquals(os.read(file), "import java.util.List;\n\nclass A{List<String> é;}\n")
  }

  project.test("a syntax error fails with the file and line, and the other files are formatted") { root =>
    val broken = root / "Broken.java"
    val other = root / "Other.java"
    os.write(broken, "class Broken {\n  void }\n")
    os.write(other, unformatted)
    val run = formatter(root)
    for action <- Seq(run.check, run.format) do {
      val error = intercept[RuntimeException](action(Seq(broken, other)))
      assert(error.getMessage.contains("Broken.java:2"), error.getMessage)
    }
    assertEquals(os.read(broken), "class Broken {\n  void }\n")
    assertEquals(os.read(other), formatted2)
  }

  test("errors have no stack traces, but keep code excerpts") {
    val stderr = "A.java:1:2: error: x\n  at = 1;\n     ^\nB.java: error: null\njava.util.NoSuchElementException\n" +
      "\tat java.base/java.util.List.getFirst(List.java:823)\n\t... 3 more\n"
    assertEquals(
      FormatterRun.withoutStackTrace(stderr),
      "A.java:1:2: error: x\n  at = 1;\n     ^\nB.java: error: null\njava.util.NoSuchElementException"
    )
  }
}
