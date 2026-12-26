package ba.sake.deder.pkl.codegen

import ba.sake.deder.pkl.config.ResolvedJavaCodegen

class CodegenCommandBuilderSuite extends munit.FunSuite {

  private val minimal = ResolvedJavaCodegen(
    sourceModules = Seq.empty,
    nonNullAnnotation = None,
    paramsAnnotation = None,
    generateGetters = false,
    generateJavadoc = false,
    implementSerializable = false,
    addGeneratedAnnotation = false,
    renames = Seq.empty,
    jvmArgs = Seq.empty
  )

  private val out = os.root / "out"
  private val module = os.root / "m" / "A.pkl"

  private val cacheArgs = Seq("--cache-dir", CodegenCommandBuilder.pklCacheDir.toString)

  test("minimal arguments: output dir, Pkl cache and modules only") {
    assertEquals(
      CodegenCommandBuilder.codegenArgs(minimal, Seq(module), out),
      Seq("--color=never", "--output-dir", out.toString) ++ cacheArgs ++ Seq(module.toNIO.toUri.toString)
    )
  }

  test("modules in a Pkl project pass its directory") {
    val dir = os.temp.dir(prefix = "pkl-project")
    try {
      os.write(dir / "PklProject", "amends \"pkl:Project\"\n")
      os.makeDir(dir / "sub")
      val args = CodegenCommandBuilder.codegenArgs(minimal, Seq(dir / "sub" / "A.pkl", dir / "B.pkl"), out)
      assertEquals(args.slice(3, 5), Seq("--project-dir", dir.toString))
    } finally os.remove.all(dir)
  }

  test("modules of different Pkl projects fail") {
    val dir = os.temp.dir(prefix = "pkl-projects")
    try {
      Seq("a", "b").foreach(p => os.write(dir / p / "PklProject", "amends \"pkl:Project\"\n", createFolders = true))
      intercept[IllegalArgumentException] {
        CodegenCommandBuilder.codegenArgs(minimal, Seq(dir / "a" / "A.pkl", dir / "b" / "B.pkl"), out)
      }
    } finally os.remove.all(dir)
  }

  test("the Pkl cache is in Deder's global cache directory, like the client's") {
    val home = "/home/u"
    def dir(env: Map[String, String], osName: String) = CodegenCommandBuilder.dederCacheDir(env, osName, home)
    assertEquals(dir(Map("DEDER_CACHE" -> "/c"), "Linux"), os.Path("/c"))
    assertEquals(dir(Map.empty, "Linux"), os.Path("/home/u/.cache/deder"))
    assertEquals(dir(Map("XDG_CACHE_HOME" -> "/x"), "Linux"), os.Path("/x/deder"))
    assertEquals(dir(Map("XDG_CACHE_HOME" -> "rel"), "Linux"), os.Path("/home/u/.cache/deder"))
    assertEquals(dir(Map.empty, "Mac OS X"), os.Path("/home/u/Library/Caches/Deder"))
  }

  test("modules are passed as file: URIs, so Windows drive letters are not read as schemes") {
    val moduleArg = CodegenCommandBuilder.codegenArgs(minimal, Seq(module), out).last
    assert(moduleArg.startsWith("file:/"), moduleArg)
    assertEquals(java.nio.file.Paths.get(java.net.URI.create(moduleArg)), module.toNIO)
  }

  test("every option maps to its flag") {
    val config = minimal.copy(
      nonNullAnnotation = Some("org.jspecify.annotations.NonNull"),
      paramsAnnotation = Some("my.Named"),
      generateGetters = true,
      generateJavadoc = true,
      implementSerializable = true,
      addGeneratedAnnotation = true,
      renames = Seq("a" -> "b", "c." -> "d.")
    )
    assertEquals(
      CodegenCommandBuilder.codegenArgs(config, Seq(module), out).drop(5).dropRight(1),
      Seq(
        "--non-null-annotation=org.jspecify.annotations.NonNull",
        "--params-annotation=my.Named",
        "--generate-getters",
        "--generate-javadoc",
        "--implement-serializable",
        "--add-generated-annotation",
        "--rename=a=b",
        "--rename=c.=d."
      )
    )
  }

  test("the command runs the main class with JVM args before -cp") {
    val jars = Seq(os.root / "a.jar", os.root / "b.jar")
    val config = minimal.copy(jvmArgs = Seq("-Xmx1g"))
    val command = CodegenCommandBuilder.command(os.root / "bin" / "java", jars, config, Seq(module), out)
    assertEquals(
      command.take(5),
      Seq(
        (os.root / "bin" / "java").toString,
        "-Xmx1g",
        "-cp",
        jars.map(_.toString).mkString(java.io.File.pathSeparator),
        CodegenCommandBuilder.MainClass
      )
    )
  }

  test("the dependency is the plain Java artifact") {
    assertEquals(CodegenCommandBuilder.dependency("0.32.2"), "org.pkl-lang:pkl-codegen-java:0.32.2")
  }
}
