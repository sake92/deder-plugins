package ba.sake.deder.mdoc

import java.io.File.pathSeparator

class MdocRunnerSuite extends munit.FunSuite {

  private val root = os.root / "project"
  private val settings = ResolvedMdocConfig(true, "2.10.0", "docs", None, Map.empty, Seq.empty, Seq.empty, Seq.empty)

  test("mdoc's Scala compiler is raised to the module's Scala version") {
    assertEquals(
      MdocRunner.mdocDependencies("2.10.0", "3.9.0").map(_.declaration),
      Seq("org.scalameta::mdoc:2.10.0", "org.scala-lang:scala3-compiler_3:3.9.0")
    )
    assertEquals(
      MdocRunner.mdocDependencies("2.10.0", "2.13.16").map(_.declaration),
      Seq(
        "org.scalameta::mdoc:2.10.0",
        "org.scala-lang:scala-compiler:2.13.16",
        "org.scala-lang:scala-reflect:2.13.16"
      )
    )
    assert(MdocRunner.mdocDependencies("2.10.0", "3.9.0").forall(_.scalaVersion == "3.9.0"))
  }

  test("paths are relative to the project root") {
    val readme = settings.copy(input = "docs/README.md", output = Some("README.md"))
    assertEquals(MdocRunner.inputPath(root, readme), root / "docs" / "README.md")
    assertEquals(MdocRunner.outputPath(root, readme), Some(root / "README.md"))
    assertEquals(MdocRunner.outputPath(root, settings), None)
  }

  test("command line") {
    val command = MdocRunner.command(
      javaCmd = "/jdk/bin/java",
      settings = settings.copy(
        variables = Map("VERSION" -> "1.0", "ORG" -> "ba.sake"),
        jvmOptions = Seq("-Xmx1g"),
        extraArgs = Seq("--exclude", "drafts/**")
      ),
      mdocClasspath = Seq(os.root / "mdoc.jar", os.root / "scala3-compiler.jar"),
      classpath = Seq(root / "classes", os.root / "lib.jar"),
      scalacOptions = Seq("-deprecation", "-feature"),
      input = root / "docs",
      output = root / "out",
      cleanTarget = true,
      check = false
    )
    assertEquals(
      command,
      Seq(
        "/jdk/bin/java",
        "-Xmx1g",
        "-cp",
        s"/mdoc.jar$pathSeparator/scala3-compiler.jar",
        "mdoc.Main",
        "--in",
        "/project/docs",
        "--out",
        "/project/out",
        "--classpath",
        s"/project/classes$pathSeparator/lib.jar",
        "--scalac-options",
        "-deprecation -feature",
        "--site.ORG",
        "ba.sake",
        "--site.VERSION",
        "1.0",
        "--clean-target",
        "--exclude",
        "drafts/**"
      )
    )
  }

  test("check mode, without scalac options") {
    val command = MdocRunner.command(
      "java",
      settings,
      Seq.empty,
      Seq.empty,
      Seq.empty,
      root / "docs",
      root / "out",
      cleanTarget = false,
      check = true
    )
    assert(command.contains("--check"))
    assert(!command.contains("--clean-target"))
    assert(!command.contains("--scalac-options"))
  }
}
