package ba.sake.deder.packager

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Packager

class PackagerConfigSuite extends munit.FunSuite {

  private def config(text: String): Packager.PackagerPluginConfig =
    PluginConfigEvaluator.evaluate(PluginSchema.file, text, classOf[Packager]).config

  private val defaultJlink = ResolvedJlinkConfig(
    false,
    Seq.empty,
    Seq("--strip-java-debug-attributes", "--no-header-files", "--no-man-pages", "--compress=zip-6")
  )

  private val defaultJpackage = ResolvedJpackageConfig(Map.empty, None, Seq.empty, Map.empty)

  private val defaultDebian = ResolvedDebianConfig(None, None, None, None, "java", false, None)

  private val defaultDocker =
    ResolvedDockerConfig("eclipse-temurin:21-jre", "launcher", None, Seq.empty, Seq("linux/amd64"), Seq.empty, Seq.empty,
      Seq.empty, Map.empty, Map.empty, None, false)

  test("unset fields fall back to the module's own values") {
    assertEquals(
      PackagerConfigNormalizer.normalize("app", config("")),
      ResolvedPackagerConfig(None, None, None, Seq.empty, Seq.empty, Seq.empty, Seq.empty, Seq.empty, defaultJlink, defaultJpackage, defaultDebian, defaultDocker)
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
        Seq.empty,
        Seq.empty,
        Seq.empty,
        defaultJlink,
        defaultJpackage,
        defaultDebian,
        defaultDocker
      )
    )
    assertEquals(PackagerConfigNormalizer.normalize("other", cfg).jvmOptions, Seq("-Xmx1g"))
  }

  test("module entries add to the listings and mappings of defaults, and replace them when written with their type") {
    val cfg = config(
      """config {
        |  defaults { jvmOptions { "-Xmx1g" }; launcherEnv { ["A"] = "1"; ["B"] = "1" }; debianDepends { "jre" } }
        |  modules {
        |    ["add"] {
        |      jvmOptions { "-Xss2m" }
        |      launcherEnv { ["B"] = "2" }
        |      debianDepends { "curl" }
        |      dockerPlatforms { "linux/arm64" }
        |      jpackageOsOptions { ["windows"] { "--win-console" } }
        |    }
        |    ["replace"] {
        |      jvmOptions = new Listing { "-Xss2m" }
        |      launcherEnv = new Mapping { ["B"] = "2" }
        |      debianDepends = null
        |      dockerPlatforms = new Listing { "linux/arm64" }
        |      jlinkOptions = new Listing { "--strip-debug" }
        |    }
        |  }
        |}""".stripMargin
    )
    val add = PackagerConfigNormalizer.normalize("add", cfg)
    assertEquals(add.jvmOptions, Seq("-Xmx1g", "-Xss2m"))
    assertEquals(add.launcherEnv, Seq("A" -> "1", "B" -> "2"))
    assertEquals(add.debian.depends, Some(Seq("jre", "curl")))
    assertEquals(add.docker.platforms, Seq("linux/amd64", "linux/arm64"))
    assertEquals(add.jpackage.optionsFor("windows"), Seq("--win-console"))
    val replace = PackagerConfigNormalizer.normalize("replace", cfg)
    assertEquals(replace.jvmOptions, Seq("-Xss2m"))
    assertEquals(replace.launcherEnv, Seq("B" -> "2"))
    assertEquals(replace.debian.depends, None)
    assertEquals(replace.docker.platforms, Seq("linux/arm64"))
    assertEquals(replace.jlink.options, Seq("--strip-debug"))
  }

  test("extraClasspath, with module overrides; it takes only paths in the package") {
    val cfg = config(
      """config {
        |  defaults { extraClasspath { "conf" } }
        |  modules { ["app"] { extraClasspath = new Listing { "etc"; "ext/*" } } }
        |}""".stripMargin
    )
    assertEquals(PackagerConfigNormalizer.normalize("app", cfg).extraClasspath, Seq("etc", "ext/*"))
    assertEquals(PackagerConfigNormalizer.normalize("other", cfg).extraClasspath, Seq("conf"))
    Seq("/etc", "a b", "$HOME/x", "*").foreach { bad =>
      intercept[Exception](config(s"""config { defaults { extraClasspath { "$bad" } } }"""))
    }
  }

  test("docker settings, with module overrides") {
    val cfg = config(
      """config {
        |  defaults { dockerBaseImage = "eclipse-temurin:25-jre"; dockerPorts { 8080 }; dockerEnv { ["A"] = "1" } }
        |  modules {
        |    ["app"] {
        |      dockerRepository = "ghcr.io/me/app"
        |      dockerTags = new Listing { "edge" }
        |      dockerPlatforms = new Listing { "linux/amd64"; "linux/arm64" }
        |      dockerEntrypoint = "java"
        |      dockerVolumes = new Listing { "/opt/app/data" }
        |      dockerCmd = new Listing { "serve" }
        |      dockerLabels = new Mapping { ["team"] = "x" }
        |      dockerUser = "1000"
        |      dockerAllowInsecureRegistries = true
        |    }
        |  }
        |}""".stripMargin
    )
    assertEquals(
      PackagerConfigNormalizer.normalize("app", cfg).docker,
      ResolvedDockerConfig("eclipse-temurin:25-jre", "java", Some("ghcr.io/me/app"), Seq("edge"),
        Seq("linux/amd64", "linux/arm64"), Seq(8080), Seq("/opt/app/data"), Seq("serve"), Map("A" -> "1"),
        Map("team" -> "x"), Some("1000"), true)
    )
  }

  test("launcher settings, with module overrides") {
    val cfg = config(
      """config {
        |  defaults { launcherEnv { ["MODE"] = "prod" } }
        |  modules { ["app"] { extraLaunchers = new Mapping { ["migrate"] = "a.Migrate" } } }
        |}""".stripMargin
    )
    val app = PackagerConfigNormalizer.normalize("app", cfg)
    assertEquals(app.extraLaunchers, Seq("migrate" -> "a.Migrate"))
    assertEquals(app.launcherEnv, Seq("MODE" -> "prod"))
    intercept[Exception](config("""config { defaults { launcherEnv { ["BAD-NAME"] = "x" } } }"""))
    intercept[Exception](config("""config { defaults { extraLaunchers { ["../evil"] = "a.Main" } } }"""))
  }

  test("jlink settings, with module overrides") {
    val cfg = config("""config { modules { ["app"] { jlink = true; jlinkModules = new Listing { "java.naming" } } } }""")
    assertEquals(
      PackagerConfigNormalizer.normalize("app", cfg).jlink,
      defaultJlink.copy(enabled = true, modules = Seq("java.naming"))
    )
  }

  test("debian settings, with module overrides") {
    val cfg = config(
      """config {
        |  defaults { debianMaintainer = "Jane <jane@example.com>" }
        |  modules { ["app"] { serverApp = true; serverUser = "svc"; debianDepends = new Listing { "openjdk-21-jre-headless" } } }
        |}""".stripMargin
    )
    assertEquals(
      PackagerConfigNormalizer.normalize("app", cfg).debian,
      defaultDebian.copy(maintainer = Some("Jane <jane@example.com>"), depends = Some(Seq("openjdk-21-jre-headless")),
        serverApp = true, serverUser = Some("svc"))
    )
    intercept[Exception](config("""config { defaults { serverUser = "Bad User" } }"""))
  }

  test("docker platform and ports are validated") {
    intercept[Exception](config("""config { defaults { dockerPlatforms { "amd64" } } }"""))
    intercept[Exception](config("""config { defaults { dockerPlatforms = new Listing {} } }"""))
    intercept[Exception](config("""config { defaults { dockerVolumes { "relative/dir" } } }"""))
    intercept[Exception](config("""config { defaults { dockerEntrypoint = "bash" } }"""))
    intercept[Exception](config("""config { defaults { dockerPorts { 70000 } } }"""))
  }

  test("jpackage types and options per OS, with module overrides") {
    val cfg = config(
      """config {
        |  defaults {
        |    jpackageTypes { ["linux"] = "deb"; ["windows"] = "msi" }
        |    jpackageOptions { "--vendor"; "Acme" }
        |    jpackageOsOptions { ["windows"] { "--win-console" } }
        |  }
        |  modules { ["app"] { jpackageAppVersion = "2.0.1"; jpackageTypes = new Mapping { ["macos"] = "pkg" } } }
        |}""".stripMargin
    )
    val other = PackagerConfigNormalizer.normalize("other", cfg).jpackage
    assertEquals(other.packageType("linux"), "deb")
    assertEquals(other.packageType("macos"), "app-image")
    assertEquals(other.optionsFor("windows"), Seq("--vendor", "Acme", "--win-console"))
    assertEquals(other.optionsFor("linux"), Seq("--vendor", "Acme"))
    val app = PackagerConfigNormalizer.normalize("app", cfg).jpackage
    assertEquals(app.appVersion, Some("2.0.1"))
    assertEquals(app.packageType("macos"), "pkg")
    assertEquals(app.packageType("linux"), "app-image")
    intercept[Exception](config("""config { defaults { jpackageAppVersion = "1.0-SNAPSHOT" } }"""))
    intercept[Exception](config("""config { defaults { jpackageTypes { ["linux"] = "zip" } } }"""))
  }
}
