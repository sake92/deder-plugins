package ba.sake.deder.springboot

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Springboot
import munit.FunSuite

class SpringBootConfigNormalizerSuite extends FunSuite {

  private def resolve(moduleId: String, pkl: String): ResolvedSpringBootConfig =
    SpringBootConfigNormalizer.normalize(
      moduleId,
      PluginConfigEvaluator.evaluate(PluginSchema.file, pkl, classOf[Springboot]).config
    )

  test("defaults resolve to expected values") {
    assertEquals(resolve("app", ""), ResolvedSpringBootConfig(true, None, Seq.empty))
  }

  test("module entries start from defaults") {
    val pkl =
      """config {
        |  defaults { mainClass = "a.Main"; jvmOptions { "-Dx=1" } }
        |  modules {
        |    ["app"] { enabled = false; mainClass = " com.example.App "; jvmOptions { "-Xmx1g"; " " } }
        |    ["same"] {}
        |  }
        |}""".stripMargin
    assertEquals(
      resolve("app", pkl),
      ResolvedSpringBootConfig(false, Some("com.example.App"), Seq("-Dx=1", "-Xmx1g"))
    )
    assertEquals(resolve("same", pkl), ResolvedSpringBootConfig(true, Some("a.Main"), Seq("-Dx=1")))
    assertEquals(resolve("other", pkl), resolve("same", pkl))
  }

  test("jar settings change with the main class, but not with JVM options") {
    def settings(mainClass: String, jvmOption: String) =
      SpringBootTasks.jarSettings(ResolvedSpringBootConfig(true, Some(mainClass), Seq(jvmOption)))
    assertNotEquals(settings("a.Main", "-Xmx1g"), settings("a.Other", "-Xmx1g"))
    assertEquals(settings("a.Main", "-Xmx1g"), settings("a.Main", "-Xmx2g"))
  }

  test("the run command has JVM options before the jar and app arguments after it") {
    val jar = os.root / "app.jar"
    assertEquals(
      SpringBootTasks.runCommand(jar, Some(os.root / "jdk"), Seq("-Xmx1g"), Seq("--server.port=0")),
      Seq((os.root / "jdk" / "bin" / "java").toString, "-Xmx1g", "-jar", jar.toString, "--server.port=0")
    )
    assertEquals(SpringBootTasks.runCommand(jar, None, Seq.empty, Seq.empty), Seq("java", "-jar", jar.toString))
  }
}
