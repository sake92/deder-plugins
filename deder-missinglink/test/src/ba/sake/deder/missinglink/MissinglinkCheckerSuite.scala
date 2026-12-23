package ba.sake.deder.missinglink

import javax.tools.ToolProvider

/** Compiles an app against lib v1, then checks it against lib v2, which lost a method and a class. */
class MissinglinkCheckerSuite extends munit.FunSuite {

  private val libV1 = Map(
    "lib/Api.java" -> (
      "package lib; public class Api { public static int kept() { return 1; } " +
        "public static int removed() { return 2; } }"
    ),
    "lib/Gone.java" -> "package lib; public class Gone { public static int value() { return 3; } }"
  )
  private val libV2 = Map(
    "lib/Api.java" -> "package lib; public class Api { public static int kept() { return 1; } }"
  )
  private val app = Map(
    "app/Main.java" ->
      """package app;
        |public class Main {
        |  public static int run() { return lib.Api.kept() + lib.Api.removed(); }
        |  public static int other() { return lib.Gone.value(); }
        |}""".stripMargin,
    "app/internal/Helper.java" ->
      "package app.internal; public class Helper { public static int run() { return lib.Api.removed(); } }"
  )

  private def compile(name: String, sources: Map[String, String], classpath: Seq[os.Path] = Nil): os.Path = {
    val dir = os.temp.dir(prefix = s"missinglink-$name")
    val files = sources.map { (rel, content) =>
      val f = dir / "src" / os.RelPath(rel)
      os.write(f, content, createFolders = true)
      f.toString
    }
    val out = dir / "classes"
    os.makeDir.all(out)
    val cpArgs = if classpath.isEmpty then Nil else Seq("-cp", classpath.mkString(java.io.File.pathSeparator))
    val args = Seq("-d", out.toString) ++ cpArgs ++ files
    assertEquals(ToolProvider.getSystemJavaCompiler.run(null, null, null, args*), 0)
    out
  }

  private lazy val v1 = compile("lib1", libV1)
  private lazy val v2 = compile("lib2", libV2)
  private lazy val appClasses = compile("app", app, Seq(v1))

  private def config(
      ignoreSource: Seq[PackageFilterSpec] = Nil,
      targetSource: Seq[PackageFilterSpec] = Nil,
      ignoreDestination: Seq[PackageFilterSpec] = Nil,
      excluded: Seq[DependencyFilterSpec] = Nil,
      scanDependencies: Boolean = false
  ) = ResolvedMissinglinkConfig(
    enabled = true,
    failOnConflicts = true,
    scanDependencies = scanDependencies,
    ignoreSourcePackages = ignoreSource,
    targetSourcePackages = targetSource,
    ignoreDestinationPackages = ignoreDestination,
    targetDestinationPackages = Nil,
    excludedDependencies = excluded
  )

  private def run(cfg: ResolvedMissinglinkConfig, lib: os.Path = v2) =
    MissinglinkChecker.check(appClasses, Seq(appClasses, lib), cfg)

  test("no conflicts when the runtime classpath matches the compile classpath") {
    assertEquals(run(config(), lib = v1).conflicts, Seq.empty)
  }

  test("reports missing methods and classes") {
    val result = run(config())
    assertEquals(result.conflicts.size, 3, MissinglinkChecker.format(result.conflicts))
    val report = MissinglinkChecker.format(result.conflicts)
    assert(report.contains("Method being called not found"), report)
    assert(report.contains("Class being called not found"), report)
    assert(report.contains("removed"), report)
    assert(report.contains("lib.Gone"), report)
    assert(report.contains("In artifact: classes"), report)
  }

  test("ignoreSourcePackages leaves out conflicts in matching calling packages") {
    val result = run(config(ignoreSource = Seq(PackageFilterSpec("app.internal", subpackages = true))))
    assertEquals(result.conflicts.size, 2)
    assertEquals(result.totalBeforeFilters, 3)
    assert(result.filterNotes.exists(_.contains("ignoreSourcePackages")), result.filterNotes)
  }

  test("a package filter without subpackages matches only that package") {
    val result = run(config(ignoreSource = Seq(PackageFilterSpec("app", subpackages = false))))
    assertEquals(result.conflicts.map(c => MissinglinkChecker.packageOf(c.dependency.fromClass)), Seq("app.internal"))
  }

  test("targetSourcePackages keeps only conflicts in matching calling packages") {
    val result = run(config(targetSource = Seq(PackageFilterSpec("app.internal", subpackages = true))))
    assertEquals(result.conflicts.size, 1)
  }

  test("ignoreDestinationPackages leaves out conflicts in matching called packages") {
    assertEquals(run(config(ignoreDestination = Seq(PackageFilterSpec("lib", subpackages = true)))).conflicts, Nil)
  }

  test("scanDependencies checks the classes of dependencies, unless they are excluded") {
    // the app's classes are on the classpath like any dependency, so scanning finds the same conflicts
    val lib = v2
    val scanned = MissinglinkChecker.check(os.temp.dir(), Seq(appClasses, lib), config(scanDependencies = true))
    assertEquals(scanned.conflicts.size, 3)
    // the app's classes are in <temp dir>/classes: match them as organization "<temp dir name>", name "classes"
    val filter = DependencyFilterSpec(appClasses.segments.toSeq.init.last, "classes")
    val excluded = MissinglinkChecker
      .check(os.temp.dir(), Seq(appClasses, lib), config(scanDependencies = true, excluded = Seq(filter)))
    assertEquals(excluded.conflicts, Nil)
  }

  test("dependency filters match the Maven repository layout") {
    val jar = os.Path("/home/u/.cache/coursier/v1/https/repo1.maven.org/maven2/org/typelevel/cats-core_3/2.13.0/a.jar")
    assert(DependencyFilterSpec("org.typelevel", "cats-core").matches(jar))
    assert(DependencyFilterSpec("org.typelevel", "").matches(jar))
    assert(!DependencyFilterSpec("org.typelevel", "cats-effect").matches(jar))
    assert(!DependencyFilterSpec("org.type", "").matches(jar))
  }
}
