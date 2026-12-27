package ba.sake.deder.sourcegen

import java.io.File

class ScriptRunnerSuite extends munit.FunSuite:

  // The Scala library and the compiler, for compiling and running scripts
  private val classpath =
    System.getProperty("java.class.path").split(File.pathSeparator).toSeq.filter(_.endsWith(".jar")).map(os.Path(_, os.pwd))

  /** Compiles and runs a script, and returns the lines it logged. */
  private def run(script: String): Seq[String] =
    val dir = os.temp.dir(prefix = "sourcegen-runner")
    val source = dir / "Script.scala"
    os.write(source, script)
    os.makeDir(dir / "classes")
    val compiled = ScriptCompiler.compile(Seq(source), classpath, dir / "classes", null)
    assertEquals(compiled, Right(()))
    os.write(dir / "config.json", "the config")
    val lines = collection.mutable.ListBuffer.empty[String]
    ScriptRunner.runScripts(dir / "classes", classpath, dir / "config.json", dir, line => lines += line)
    lines.toSeq

  test("runs every @main with the config path, and logs their output") {
    val lines = run("""
      @main def first(config: String): Unit = println("1: " + java.nio.file.Files.readString(java.nio.file.Path.of(config)))
      @main def second(config: String): Unit = System.err.println("2: to stderr")
    """)
    assertEquals(
      lines,
      Seq("Running sourcegen script: first", "1: the config", "Running sourcegen script: second", "2: to stderr")
    )
  }

  test("a script that exits does not end this JVM: 0 is a success, others a failure") {
    run("@main def ok(config: String): Unit = sys.exit(0)")
    val error = intercept[RuntimeException](run("@main def bad(config: String): Unit = sys.exit(3)"))
    assert(error.getMessage.contains("bad failed with exit code 3"), error.getMessage)
  }

  test("an exception in a script fails") {
    val error = intercept[RuntimeException](run("""@main def broken(config: String): Unit = sys.error("oops")"""))
    assert(error.getMessage.contains("broken failed"), error.getMessage)
  }
