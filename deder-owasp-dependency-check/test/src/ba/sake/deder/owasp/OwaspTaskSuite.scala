package ba.sake.deder.owasp

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Owasp
import java.util.{List as JList, Map as JMap}

class OwaspTaskSuite extends munit.FunSuite {
  private def defaults = new Owasp.ModuleConfig(true, "12.2.2", JList.of("HTML", "JSON"), null, JList.of(), ".deder/data", JList.of())

  test("module entries start from defaults and can configure a threshold") {
    val pkl =
      """config {
        |  modules {
        |    ["app"] { failOnCvss = 7.0; formats = new Listing { "SARIF" } }
        |    ["add"] { formats { "SARIF" } }
        |  }
        |}""".stripMargin
    val config = PluginConfigEvaluator.evaluate(PluginSchema.file, pkl, classOf[Owasp]).config
    val result = OwaspTask.normalize("app", config)
    assertEquals(result.threshold, Some(7.0))
    assertEquals(result.formats, Seq("SARIF"))
    assertEquals(result.version, "12.2.2")
    assertEquals(OwaspTask.normalize("add", config).formats, Seq("HTML", "JSON", "SARIF"))
    assertEquals(OwaspTask.normalize("other", config).threshold, None)
  }

  test("rejects invalid thresholds and options owned by the plugin") {
    val badThreshold = new Owasp.OwaspPluginConfig(defaults.withFailOnCvss(11.0), JMap.of())
    intercept[IllegalArgumentException](OwaspTask.normalize("app", badThreshold))
    val badArgs = new Owasp.OwaspPluginConfig(defaults.withExtraArgs(JList.of("--out=/tmp")), JMap.of())
    intercept[IllegalArgumentException](OwaspTask.normalize("app", badArgs))
  }

  test("scan arguments include each unique jar, formats and threshold") {
    val settings = ScanConfig(true, "12.2.2", Seq("HTML", "JSON"), Some(7.0), Seq.empty, "data", Seq("--noupdate"))
    val jar = os.Path("/tmp/example.jar")
    val args = OwaspTask.arguments(settings, "app", Seq(jar, jar), os.Path("/tmp/reports"), os.Path("/tmp/data"), os.pwd)
    assertEquals(args.count(_ == "--scan"), 1)
    assertEquals(args.count(_ == "--format"), 2)
    assert(args.contains("7.0"))
    assert(args.contains("--noupdate"))
  }

  test("disabled modules and modules without dependency jars are skipped, not failed") {
    val settings = ScanConfig(true, "12.2.2", Seq("HTML"), None, Seq.empty, "data", Seq.empty)
    val jars = Seq(os.Path("/tmp/a.jar"))
    assertEquals(OwaspTask.skipReason(settings, "app", jars), None)
    assert(OwaspTask.skipReason(settings, "app", Seq.empty).exists(_.contains("no dependency jars")))
    assert(OwaspTask.skipReason(settings.copy(enabled = false), "app", jars).exists(_.contains("disabled")))
  }

  test("the output of the scan is logged, errors too, and the exit code is kept") {
    assume(!scala.util.Properties.isWin)
    val lines = collection.mutable.ListBuffer.empty[String]
    val result = OwaspTask.runLogged(Seq("sh", "-c", "echo out; echo err >&2; exit 3"), os.pwd, line => lines += line)
    assertEquals(lines.toList, List("out", "err"))
    assertEquals(result.exitCode, 3)
  }
}
