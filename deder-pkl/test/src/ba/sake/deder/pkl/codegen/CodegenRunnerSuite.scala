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

  dirs.test("a module in a Pkl project imports its dependencies as @name") { dir =>
    // a local dependency, so the test needs no network
    os.write(
      dir / "lib" / "PklProject",
      """amends "pkl:Project"
        |package {
        |  name = "lib"
        |  baseUri = "package://example.com/lib"
        |  version = "1.0.0"
        |  packageZipUrl = "https://example.com/lib@1.0.0.zip"
        |}
        |""".stripMargin,
      createFolders = true
    )
    os.write(dir / "lib" / "Base.pkl", "module example.Base\n\nopen class Plugin { id: String }\n")
    os.write(
      dir / "schema" / "PklProject",
      """amends "pkl:Project"
        |dependencies { ["lib"] = import("../lib/PklProject") }
        |""".stripMargin,
      createFolders = true
    )
    os.write(
      dir / "schema" / "PklProject.deps.json",
      """{
        |  "schemaVersion": 1,
        |  "resolvedDependencies": {
        |    "package://example.com/lib@1": { "type": "local", "uri": "projectpackage://example.com/lib@1.0.0", "path": "../lib" }
        |  }
        |}
        |""".stripMargin
    )
    val module = dir / "schema" / "MyPlugin.pkl"
    os.write(
      module,
      """module example.MyPlugin
        |
        |import "@lib/Base.pkl"
        |
        |class MyPlugin extends Base.Plugin { id = "my" }
        |""".stripMargin
    )

    val output = CodegenRunner.run(CodegenRunner.javaExecutable(None), testClasspath, config, Seq(module), dir / "work", dir)

    val generated = output.javaDir / "com" / "example" / "MyPlugin.java"
    assert(os.isFile(generated), os.walk(dir / "work").mkString("\n"))
  }
}
