package ba.sake.deder.japicmp

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Japicmp

/** Runs japicmp in its own JVM, like the plugin does, with japicmp from the test classpath. */
class JapicmpRunSuite extends munit.FunSuite {

  override val munitTimeout = scala.concurrent.duration.Duration(120, "s")

  private val tmp = FunFixture[os.Path](_ => os.temp.dir(prefix = "deder-japicmp"), os.remove.all(_))

  private val toolClasspath =
    sys.props("java.class.path").split(java.io.File.pathSeparator).toSeq.filter(_.nonEmpty).map(os.Path(_, os.pwd))

  private def settings(text: String): JapicmpSettings =
    JapicmpSettings.resolve(
      "lib",
      PluginConfigEvaluator.evaluate(PluginSchema.file, s"config { defaults { $text } }", classOf[Japicmp]).config
    )

  private def jar(dir: os.Path, name: String, classpath: Seq[os.Path], sources: (String, String)*): os.Path = {
    val bin = os.Path(sys.props("java.home")) / "bin"
    val files = sources.map { (file, code) =>
      val path = dir / s"$name-src" / os.SubPath(file)
      os.write(path, code, createFolders = true)
      path
    }
    val classes = dir / s"$name-classes"
    os.makeDir(classes)
    val cp = (classes +: classpath).mkString(java.io.File.pathSeparator)
    os.proc(bin / "javac", "-cp", cp, "-d", classes, files).call()
    val jar = dir / s"$name.jar"
    os.proc(bin / "jar", "cf", jar, "-C", classes, ".").call()
    jar
  }

  private def side(jars: os.Path*): ApiSide = ApiSide(jars, Seq.empty)

  private def run(dir: os.Path, oldSide: ApiSide, newSide: ApiSide, config: String): (RunResult, os.Path) = {
    val out = os.temp.dir(dir)
    (JapicmpRun.run(toolClasspath, oldSide, newSide, settings(config), out), out)
  }

  private val api = "a/Api.java" -> "package a; public class Api { public void one() {} public void two() {} }"
  private val smallerApi = "a/Api.java" -> "package a; public class Api { public void one() {} }"

  tmp.test("writes all the reports, and fails only for forbidden changes") { dir =>
    val oldSide = side(jar(dir, "lib-1.0.0", Seq.empty, api))
    val newSide = side(jar(dir, "lib-1.1.0", Seq.empty, smallerApi))
    val (result, out) = run(dir, oldSide, newSide, "")
    assertEquals(result, RunResult("1.0.0", None))
    for report <- Seq(JapicmpRun.HtmlReport, JapicmpRun.XmlReport, JapicmpRun.MarkdownReport, JapicmpRun.TextReport) do
      assert(os.read(out / report).contains("two"), report)

    for option <- Seq("Binary", "Source", "Semver") do {
      val (failed, failedOut) = run(dir, oldSide, newSide, s"failOn${option}Incompatibility = true")
      assert(failed.incompatibility.nonEmpty, option)
      assert(os.read(failedOut / JapicmpRun.MarkdownReport).contains("two"), option)
    }
    // only additions
    assertEquals(run(dir, newSide, oldSide, "failOnBinaryIncompatibility = true")._1, RunResult("0.0.1", None))
  }

  tmp.test("excluded packages can be the types of compared classes") { dir =>
    val internal = "a/internal/Base.java" -> "package a.internal; public class Base { public void hidden() {} }"
    val module = "a/m/internal/Base.java" -> "package a.m.internal; public class Base {}"
    val public = "a/Api.java" -> "package a; public class Api extends a.internal.Base { public void one() {} }"
    val oldSide = side(jar(dir, "lib-1.0.0", Seq.empty, public, internal, module))
    val changedInternal = "a/internal/Base.java" -> "package a.internal; public class Base { public void other() {} }"
    val newSide = side(jar(dir, "lib-1.0.1", Seq.empty, public, changedInternal))
    val (_, out) = run(dir, oldSide, newSide, """excludes { "a.internal"; "a.*.internal" }""")
    val report = os.read(out / JapicmpRun.TextReport)
    assert(!report.contains("CLASS: PUBLIC a.internal"), report)
    assert(!report.contains("a.m.internal"), report)
  }

  tmp.test("many old JARs are compared as one") { dir =>
    val first = jar(dir, "first-1.0.0", Seq.empty, api)
    val second = jar(dir, "second-1.0.0", Seq.empty, "b/B.java" -> "package b; public class B {}")
    val shim = side(jar(dir, "shim-1.0.0", Seq.empty, api))
    val (result, out) = run(dir, side(first, second), shim, "")
    assertEquals(result.semver, "1.0.0")
    assert(os.read(out / JapicmpRun.TextReport).contains("REMOVED CLASS: PUBLIC(-) b.B"))
    assertEquals(run(dir, side(first, second), shim, """includes { "a.Api" }""")._1.semver, "0.0.1")
  }

  tmp.test("a superclass missing on the classpath is an error with a hint") { dir =>
    val base = jar(dir, "base", Seq.empty, "b/Base.java" -> "package b; public class Base {}")
    val lib = jar(dir, "lib-1.0.0", Seq(base), "a/Api.java" -> "package a; public class Api extends b.Base {}")
    val error = intercept[RuntimeException](run(dir, side(lib), side(lib), ""))
    assert(error.getMessage.contains("ignoreMissingClasses = true"), error.getMessage)
    run(dir, side(lib), side(lib), "ignoreMissingClasses = true")
    val complete = ApiSide(Seq(lib), Seq(base))
    run(dir, complete, complete, "")
  }

  tmp.test("the combined report has the page of every module in a frame") { dir =>
    val newSide = side(jar(dir, "lib-1.0.0", Seq.empty, api))
    val reports = Seq("one", "two").map { id =>
      val (result, out) = run(dir, newSide, newSide, "")
      ModuleReport(id, "x:lib:1", "x:lib:2", result.semver, None, out)
    }
    CombinedReport.write(reports, dir)
    val html = os.read(dir / CombinedReport.HtmlFile)
    assertEquals("<iframe ".r.findAllIn(html).size, 2)
    // the pages are escaped, so their elements are not part of this document
    assertEquals("<body".r.findAllIn(html).size, 1)
    assert(os.read(dir / CombinedReport.TextFile).contains(" two: x:lib:2 vs x:lib:1"))
  }
}
