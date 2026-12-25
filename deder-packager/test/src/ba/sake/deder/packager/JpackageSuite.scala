package ba.sake.deder.packager

import scala.concurrent.duration.*

class JpackageSuite extends munit.FunSuite {

  // jpackage and jlink are slow on busy CI machines, where the default 30s is not enough
  override val munitTimeout: Duration = 3.minutes

  test("OS names map to the OS keys of the config") {
    assertEquals(Jpackage.osKey("Mac OS X"), "macos")
    assertEquals(Jpackage.osKey("Windows 11"), "windows")
    assertEquals(Jpackage.osKey("Linux"), "linux")
  }

  test("the app version is the numeric start of the version") {
    assertEquals(Jpackage.appVersion("1.2.3"), Some("1.2.3"))
    assertEquals(Jpackage.appVersion("1.2.3-SNAPSHOT"), Some("1.2.3"))
    assertEquals(Jpackage.appVersion("0.5.0-3-gabcdef"), Some("0.5.0"))
    assertEquals(Jpackage.appVersion("v1"), None)
  }

  test("input JARs are numbered, so their order survives jpackage listing them by name") {
    val names = Seq("app.jar", "core.jar", "a-lib.jar").zipWithIndex.map((n, i) => Jpackage.inputName(i, n))
    assertEquals(names, Seq("001-app.jar", "002-core.jar", "003-a-lib.jar"))
    assertEquals(names.sorted, names)
  }

  private val settings = Jpackage.Settings(
    packageType = "deb",
    name = "greeter",
    mainJar = "001-app.jar",
    mainClass = "example.run",
    appVersion = Some("1.0.0"),
    jvmOptions = Seq("-Xmx1g"),
    runtimeImage = Some(os.root / "rt"),
    extraLaunchers = Seq("upper" -> os.root / "upper.properties"),
    options = Seq("--vendor", "Acme")
  )

  test("arguments") {
    assertEquals(
      Jpackage.arguments(settings, os.root / "in", os.root / "out"),
      Seq("--type", "deb", "--name", "greeter", "--input", (os.root / "in").toString, "--main-jar", "001-app.jar",
        "--main-class", "example.run", "--dest", (os.root / "out").toString, "--app-version", "1.0.0",
        "--runtime-image", (os.root / "rt").toString, "--java-options", "-Xmx1g", "--add-launcher",
        s"upper=${os.root / "upper.properties"}", "--vendor", "Acme")
    )
  }

  test("the configured options win over the app version and runtime image") {
    val args = Jpackage.arguments(
      settings.copy(options = Seq("--app-version", "1.0.0", "--runtime-image", "/jdk")),
      os.root / "in",
      os.root / "out"
    )
    assertEquals(args.count(_ == "--app-version"), 1)
    assertEquals(args.count(_ == "--runtime-image"), 1)
    assert(args.endsWith(Seq("--app-version", "1.0.0", "--runtime-image", "/jdk")))
  }

  test("jpackage makes an app image of a real JAR") {
    val jdk = Jlink.jdkHome(None)
    assume(os.exists(jdk / "bin" / "jpackage") || os.exists(jdk / "bin" / "jpackage.exe"), s"$jdk has no jpackage")
    val dir = os.temp.dir()
    try {
      val osLib = os.Path(classOf[os.Path].getProtectionDomain.getCodeSource.getLocation.toURI)
      os.copy(osLib, dir / "in" / "001-os-lib.jar", createFolders = true)
      os.makeDir(dir / "out")
      val made = Jpackage.run(
        jdk,
        settings.copy(packageType = "app-image", mainJar = "001-os-lib.jar", mainClass = "os.Path",
          runtimeImage = None, extraLaunchers = Seq.empty,
          // a small runtime, instead of one with all the modules of the JDK
          options = Seq("--add-modules", "java.base")),
        dir / "in",
        dir / "out",
        cwd = dir
      )
      assert(os.isDir(made), made)
      assert(made.last.startsWith("greeter"), made)
    } finally os.remove.all(dir)
  }
}
