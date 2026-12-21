package ba.sake.deder.packager

class PackagerTasksSuite extends munit.FunSuite {

  private val root = os.root / "p"

  test("lib has the module JARs first, then the dependency JARs, without classes and resource directories") {
    val app = root / "out/app/jar/app.jar"
    val core = root / "out/core/jar/core.jar"
    val runClasspath = Seq(root / "out/app/compile/classes", root / "app/resources", root / "cache/a/a-1.0.jar", core)
    assertEquals(
      PackagerTasks.libLayout(Seq(app, core), runClasspath),
      Seq(app -> "app.jar", core -> "core.jar", (root / "cache/a/a-1.0.jar") -> "a-1.0.jar")
    )
  }

  test("JARs with the same file name both end up in lib") {
    val (a, b) = (root / "g1/x-1.0.jar", root / "g2/x-1.0.jar")
    val names = PackagerTasks.libLayout(Seq.empty, Seq(a, b)).map(_._2)
    assertEquals(names.head, "x-1.0.jar")
    assert(names(1).endsWith("-x-1.0.jar") && names(1) != names.head, names)
  }

  test("the package name has the version when there is one") {
    assertEquals(PackagerTasks.packageBaseName("app", Some("1.0")), "app-1.0")
    assertEquals(PackagerTasks.packageBaseName("app", None), "app")
  }
}
