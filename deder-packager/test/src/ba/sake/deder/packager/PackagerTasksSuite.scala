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

  test("JARs with the same file name get the fewest directories above them that tell them apart") {
    val (a, b) = (root / "g1/x-1.0.jar", root / "g2/x-1.0.jar")
    assertEquals(PackagerTasks.libLayout(Seq.empty, Seq(a, b)).map(_._2), Seq("g1-x-1.0.jar", "g2-x-1.0.jar"))
  }

  test("in the coursier cache, colliding JARs are named after their group") {
    val cache = root / "cache/https/repo1.maven.org/maven2"
    val (a, b, c) = (cache / "org/typelevel/cats-core/2.0/cats-core-2.0.jar",
      cache / "com/typelevel/cats-core/2.0/cats-core-2.0.jar", cache / "org/other/x/1.0/x-1.0.jar")
    assertEquals(PackagerTasks.libLayout(Seq.empty, Seq(a, b, c)).map(_._2),
      Seq("org.typelevel-cats-core-2.0.jar", "com.typelevel-cats-core-2.0.jar", "x-1.0.jar"))
  }

  test("a qualified name that is another JAR's plain name falls back to a hash") {
    val jars = Seq(root / "a/x.jar", root / "b/x.jar", root / "c/a-x.jar")
    val names = PackagerTasks.libLayout(Seq.empty, jars).map(_._2)
    assertEquals(names.distinct.size, 3, names)
    assert(names.head.endsWith("-x.jar") && names.head != "a-x.jar", names)
  }

  test("extraClasspath paths must be in the package") {
    val dir = os.temp.dir()
    try {
      os.makeDir.all(dir / "conf")
      os.makeDir.all(dir / "ext")
      PackagerTasks.checkExtraClasspath(dir, Seq("conf", "ext/*"))
      val missing = intercept[RuntimeException](PackagerTasks.checkExtraClasspath(dir, Seq("etc")))
      assert(missing.getMessage.contains("mappings"), missing.getMessage)
      intercept[RuntimeException](PackagerTasks.checkExtraClasspath(dir, Seq("conf/../..")))
    } finally os.remove.all(dir)
  }

  test("the package name has the version when there is one") {
    assertEquals(PackagerTasks.packageBaseName("app", Some("1.0")), "app-1.0")
    assertEquals(PackagerTasks.packageBaseName("app", None), "app")
  }
}
