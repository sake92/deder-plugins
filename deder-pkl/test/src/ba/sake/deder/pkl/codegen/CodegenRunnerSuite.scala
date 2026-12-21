package ba.sake.deder.pkl.codegen

import ba.sake.deder.pkl.config.ResolvedJavaCodegen

/** Runs the real pkl-codegen-java, which is a test dependency, in a forked JVM. */
class CodegenRunnerSuite extends munit.FunSuite {

  private val config = ResolvedJavaCodegen(
    sourceModules = Seq.empty,
    nonNullAnnotation = Some("org.jspecify.annotations.NonNull"),
    paramsAnnotation = None,
    generateGetters = false,
    generateJavadoc = false,
    implementSerializable = false,
    addGeneratedAnnotation = false,
    renames = Seq("example." -> "com.example."),
    jvmArgs = Seq.empty
  )

  private def testClasspath: Seq[os.Path] =
    System.getProperty("java.class.path").split(java.io.File.pathSeparator).toSeq.filter(_.nonEmpty).map(os.Path(_))

  private val dirs = FunFixture[os.Path](
    setup = _ => os.temp.dir(prefix = "pkl-runner"),
    teardown = dir => os.remove.all(dir)
  )

  dirs.test("generates Java classes and timestamp-free class mappings") { dir =>
    val module = dir / "AppConfig.pkl"
    os.write(
      module,
      """module example.AppConfig
        |
        |import "Common.pkl"
        |
        |name: String
        |port: Int = 8080
        |common: Common
        |""".stripMargin
    )
    os.write(dir / "Common.pkl", "module example.Common\n\ndebug: Boolean = false\n")

    val output = CodegenRunner.run(
      javaExecutable = CodegenRunner.javaExecutable(None),
      classpath = testClasspath,
      config = config,
      sourceModules = Seq(module),
      workDir = dir / "work",
      cwd = dir
    )

    val appConfig = output.javaDir / "com" / "example" / "AppConfig.java"
    assert(os.isFile(appConfig), os.walk(dir / "work").mkString("\n"))
    val source = os.read(appConfig)
    assert(source.contains("package com.example;"), source)
    assert(source.contains("org.jspecify.annotations.NonNull"), source)

    val mappings = os.walk(output.resourcesDir).filter(_.ext == "properties")
    assert(mappings.nonEmpty, os.walk(dir / "work").mkString("\n"))
    mappings.foreach { file =>
      val text = os.read(file)
      assert(!text.linesIterator.exists(_.startsWith("#")), text)
      assert(text.contains("com.example.AppConfig"), text)
    }
  }

  dirs.test("a codegen error fails with the tool's message") { dir =>
    val module = dir / "Broken.pkl"
    os.write(module, "module Broken\n\nfoo: NoSuchType\n")
    val error = intercept[RuntimeException] {
      CodegenRunner.run(CodegenRunner.javaExecutable(None), testClasspath, config, Seq(module), dir / "work", dir)
    }
    assert(error.getMessage.contains("pkl-codegen-java failed"), error.getMessage)
    assert(error.getMessage.contains("NoSuchType"), error.getMessage)
  }
}
