package ba.sake.deder.springboot

import ba.sake.deder.plugins.Springboot
import munit.FunSuite

import java.util.{List as JList, Map as JMap}

class SpringBootConfigNormalizerSuite extends FunSuite {

  private val defaults = new Springboot.ModuleDefaults(true, null, JList.of())

  test("defaults resolve to expected values") {
    val config = new Springboot.SpringBootPluginConfig(defaults, JMap.of())
    val resolved = SpringBootConfigNormalizer.normalize("app", config)
    assertEquals(resolved, ResolvedSpringBootConfig(true, None, Seq.empty))
  }

  test("module override shadows defaults") {
    val over = new Springboot.ModuleOverride(false, " com.example.App ", JList.of("-Xmx1g", " "))
    val config = new Springboot.SpringBootPluginConfig(defaults, JMap.of("app", over))
    val resolved = SpringBootConfigNormalizer.normalize("app", config)
    assertEquals(resolved, ResolvedSpringBootConfig(false, Some("com.example.App"), Seq("-Xmx1g")))
    // other modules keep defaults
    assertEquals(SpringBootConfigNormalizer.normalize("other", config).enabled, true)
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

  test("null override fields fall back to defaults") {
    val d = new Springboot.ModuleDefaults(true, "a.Main", JList.of("-Dx=1"))
    val over = new Springboot.ModuleOverride(null, null, null)
    val config = new Springboot.SpringBootPluginConfig(d, JMap.of("app", over))
    val resolved = SpringBootConfigNormalizer.normalize("app", config)
    assertEquals(resolved, ResolvedSpringBootConfig(true, Some("a.Main"), Seq("-Dx=1")))
  }
}
