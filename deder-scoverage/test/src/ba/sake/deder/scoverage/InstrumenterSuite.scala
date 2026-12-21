package ba.sake.deder.scoverage

import java.io.File

class InstrumenterSuite extends munit.FunSuite {

  private val root = os.root / "project"
  private val noExcludes = ResolvedScoverageConfig(true, "2.5.2", Seq.empty, Seq.empty, 0, 0)

  private def args(scalaVersion: String, config: ResolvedScoverageConfig = noExcludes, scalacOptions: Seq[String] = Seq.empty) =
    Instrumenter.compilerArgs(
      scalaVersion = scalaVersion,
      config = config,
      scalacOptions = scalacOptions,
      scalacPlugins = Seq(root / "kind-projector.jar"),
      scoveragePlugin = Seq(root / "plugin.jar", root / "domain.jar"),
      classpath = Seq(root / "lib.jar", root / "classes"),
      outputDir = root / "out/classes",
      dataDir = root / "out/data",
      sourceRoot = root,
      sources = Seq(root / "src/A.scala")
    )

  test("Scala 3 uses the compiler's built-in coverage") {
    assertEquals(
      args("3.9.0", scalacOptions = Seq("-deprecation")),
      Seq(
        "-deprecation",
        s"-Xplugin:${root / "kind-projector.jar"}",
        s"-coverage-out:${root / "out/data"}",
        "-sourceroot",
        root.toString,
        "-d",
        (root / "out/classes").toString,
        "-classpath",
        s"${root / "lib.jar"}${File.pathSeparator}${root / "classes"}",
        (root / "src/A.scala").toString
      )
    )
    assertEquals(Instrumenter.compilerDependency("3.9.0"), "org.scala-lang::scala3-compiler:3.9.0")
    assertEquals(Instrumenter.compilerMainClass("3.9.0"), "dotty.tools.dotc.Main")
  }

  test("Scala 2 uses the scoverage compiler plugin") {
    val result = args("2.13.18")
    assert(result.contains(s"-Xplugin:${root / "plugin.jar"}${File.pathSeparator}${root / "domain.jar"}"), result)
    assert(result.contains(s"-P:scoverage:dataDir:${root / "out/data"}"), result)
    assert(result.contains(s"-P:scoverage:sourceRoot:$root"), result)
    assert(!result.exists(_.startsWith("-coverage")), result)
    assertEquals(Instrumenter.compilerDependency("2.13.18"), "org.scala-lang:scala-compiler:2.13.18")
    assertEquals(Instrumenter.compilerMainClass("2.13.18"), "scala.tools.nsc.Main")
  }

  test("excludes are passed in each compiler's syntax") {
    val config = noExcludes.copy(excludedPackages = Seq("a\\..*", "b"), excludedFiles = Seq(".*Main.scala"))
    val scala3 = args("3.9.0", config)
    assert(scala3.contains("-coverage-exclude-classlikes:a\\..*,b"), scala3)
    assert(scala3.contains("-coverage-exclude-files:.*Main.scala"), scala3)
    val scala2 = args("2.13.18", config)
    assert(scala2.contains("-P:scoverage:excludedPackages:a\\..*;b"), scala2)
    assert(scala2.contains("-P:scoverage:excludedFiles:.*Main.scala"), scala2)
  }

  test("options the instrumented compile sets itself are dropped from scalacOptions") {
    val options = Seq("-feature", "-d", "x", "-classpath", "y", "-Xsemanticdb", "-semanticdb-target:z",
      "-coverage-out:old", "-sourceroot", "r", "-Wunused:all")
    assertEquals(Instrumenter.filterOptions(options), Seq("-feature", "-Wunused:all"))
  }

  test("argfile has one argument per line, quoting those with spaces") {
    assertEquals(Instrumenter.argfileContent(Seq("-d", "/a b/c")), "-d\n\"/a b/c\"\n")
  }
}
