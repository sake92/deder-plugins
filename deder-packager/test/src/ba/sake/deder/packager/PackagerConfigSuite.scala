package ba.sake.deder.packager

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Packager

class PackagerConfigSuite extends munit.FunSuite {

  private def config(text: String): Packager.PackagerPluginConfig =
    PluginConfigEvaluator.evaluate("PackagerPlugin.pkl", text, classOf[Packager]).config

  private val defaultJlink = ResolvedJlinkConfig(
    false,
    Seq.empty,
    Seq("--strip-debug", "--no-header-files", "--no-man-pages", "--compress=zip-6")
  )

  private val defaultDocker =
    ResolvedDockerConfig("eclipse-temurin:21-jre", None, Seq.empty, "linux/amd64", Seq.empty, Map.empty, Map.empty, None, false)

  test("unset fields fall back to the module's own values") {
    assertEquals(
      PackagerConfigNormalizer.normalize("app", config("")),
      ResolvedPackagerConfig(None, None, None, Seq.empty, Seq.empty, defaultJlink, defaultDocker)
    )
  }

  test("module overrides shadow defaults") {
    val cfg = config(
      """config {
        |  defaults { jvmOptions { "-Xmx1g" }; mappings { ["conf/a.conf"] = "conf/a.conf" } }
        |  modules { ["app"] { name = "myapp"; version = "1.2.3"; mainClass = "a.Main"; jvmOptions = new Listing { "-Xss2m" } } }
        |}""".stripMargin
    )
    assertEquals(
      PackagerConfigNormalizer.normalize("app", cfg),
      ResolvedPackagerConfig(
        Some("myapp"),
        Some("1.2.3"),
        Some("a.Main"),
        Seq("-Xss2m"),
        Seq("conf/a.conf" -> "conf/a.conf"),
        defaultJlink,
        defaultDocker
      )
    )
    assertEquals(PackagerConfigNormalizer.normalize("other", cfg).jvmOptions, Seq("-Xmx1g"))
  }

  test("docker settings, with module overrides") {
    val cfg = config(
      """config {
        |  defaults { dockerBaseImage = "eclipse-temurin:25-jre"; dockerPorts { 8080 }; dockerEnv { ["A"] = "1" } }
        |  modules {
        |    ["app"] {
        |      dockerRepository = "ghcr.io/me/app"
        |      dockerTags = new Listing { "edge" }
        |      dockerPlatform = "linux/arm64"
        |      dockerLabels = new Mapping { ["team"] = "x" }
        |      dockerUser = "1000"
        |      dockerAllowInsecureRegistries = true
        |    }
        |  }
        |}""".stripMargin
    )
    assertEquals(
      PackagerConfigNormalizer.normalize("app", cfg).docker,
      ResolvedDockerConfig("eclipse-temurin:25-jre", Some("ghcr.io/me/app"), Seq("edge"), "linux/arm64", Seq(8080),
        Map("A" -> "1"), Map("team" -> "x"), Some("1000"), true)
    )
  }

  test("jlink settings, with module overrides") {
    val cfg = config("""config { modules { ["app"] { jlink = true; jlinkModules = new Listing { "java.naming" } } } }""")
    assertEquals(
      PackagerConfigNormalizer.normalize("app", cfg).jlink,
      defaultJlink.copy(enabled = true, modules = Seq("java.naming"))
    )
  }

  test("docker platform and ports are validated") {
    intercept[Exception](config("""config { defaults { dockerPlatform = "amd64" } }"""))
    intercept[Exception](config("""config { defaults { dockerPorts { 70000 } } }"""))
  }
}
