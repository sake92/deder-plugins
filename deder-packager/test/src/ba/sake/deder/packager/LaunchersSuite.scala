package ba.sake.deder.packager

import scala.util.Properties

class LaunchersSuite extends munit.FunSuite {

  /** Runs the Unix launcher with a fake `java` that prints its arguments, one per line. */
  private def runUnix(
      args: Seq[String],
      jvmOptions: Seq[String] = Seq.empty,
      ini: Option[String] = None,
      javaOpts: String = "",
      bundledRuntime: Boolean = false,
      env: Map[String, String] = Map.empty,
      launcherEnv: Seq[(String, String)] = Seq.empty,
      extraClasspath: Seq[String] = Seq.empty,
      stderr: Boolean = false
  ): Seq[String] = {
    val dir = os.temp.dir(prefix = "app home ") // a space, to check quoting
    try {
      val fakeJava = "#!/bin/sh\nfor a in \"$@\"; do echo \"$a\"; done\n"
      os.write(dir / "jdk" / "bin" / "java", fakeJava, createFolders = true, perms = "rwxr-xr-x")
      if bundledRuntime then
        os.write(dir / "jre" / "bin" / "java", "#!/bin/sh\necho bundled\n", createFolders = true, perms = "rwxr-xr-x")
      val spec = LauncherSpec("a.Main", Seq("app.jar", "dep.jar"), jvmOptions, "APP_OPTS", launcherEnv, extraClasspath)
      os.write(dir / "bin" / "app", Launchers.unix(spec), createFolders = true, perms = "rwxr-xr-x")
      os.write(dir / "other-jdk" / "bin" / "java", "#!/bin/sh\necho other\n", createFolders = true, perms = "rwxr-xr-x")
      ini.foreach(text => os.write(dir / "conf" / "application.ini", text, createFolders = true))
      val home = os.Path((dir / "bin").toNIO.toRealPath()) / os.up
      val result = os.proc("sh", dir / "bin" / "app", args.map(_.replace("$DIR", dir.toString))).call(
        env = Map("JAVA_HOME" -> (dir / "jdk").toString, "JAVA_OPTS" -> javaOpts) ++ env,
        mergeErrIntoOut = stderr
      )
      // JAVA_HOME first: on Linux home and dir are the same path (on macOS home is under /private)
      result.out.lines().map(_.replace((dir / "jdk").toString, "$DIR/jdk").replace(home.toString, "$HOME")
        .replace(dir.toString, "$DIR"))
    } finally os.remove.all(dir)
  }

  private val classpathAndMain = Seq("-cp", "$HOME/lib/app.jar:$HOME/lib/dep.jar", "a.Main")

  test("the Unix launcher runs the main class with the JARs in order, passing arguments unchanged") {
    assume(!Properties.isWin)
    assertEquals(runUnix(Seq("a b", "it's", "")), classpathAndMain ++ Seq("a b", "it's", ""))
  }

  test("extraClasspath comes before the JARs of lib") {
    assume(!Properties.isWin)
    assertEquals(
      runUnix(Seq.empty, extraClasspath = Seq("conf", "ext/*")),
      Seq("-cp", "$HOME/conf:$HOME/ext/*:$HOME/lib/app.jar:$HOME/lib/dep.jar", "a.Main")
    )
  }

  test("CDPATH does not change the package directory") {
    assume(!Properties.isWin)
    assertEquals(runUnix(Seq.empty, env = Map("CDPATH" -> ".:/tmp")), classpathAndMain)
  }

  test("a * in the options variables is not expanded to file names") {
    assume(!Properties.isWin)
    assertEquals(runUnix(Seq("*"), javaOpts = "-Da=* /*"), Seq("-Da=*", "/*") ++ classpathAndMain :+ "*")
  }

  test("-java-home picks the Java installation, before the bundled runtime") {
    assume(!Properties.isWin)
    assertEquals(runUnix(Seq("-java-home", "$DIR/other-jdk", "x"), bundledRuntime = true), Seq("other"))
  }

  test("the application's own options variable comes after JAVA_OPTS") {
    assume(!Properties.isWin)
    assertEquals(
      runUnix(Seq("-Dc=3"), javaOpts = "-Da=1", env = Map("APP_OPTS" -> "-Db=2 -Xss2m")),
      Seq("-Da=1", "-Db=2", "-Xss2m", "-Dc=3") ++ classpathAndMain
    )
  }

  test("-v prints the command, -h prints the usage") {
    assume(!Properties.isWin)
    val verbose = runUnix(Seq("-v", "x"), stderr = true)
    assert(verbose.head.startsWith("Running: $DIR/jdk/bin/java -cp $HOME/lib/app.jar"), verbose)
    assertEquals(verbose.tail, classpathAndMain :+ "x")
    val help = runUnix(Seq("--help", "x"))
    assert(help.head.startsWith("Usage: app [options]"), help)
    assert(help.exists(_.contains("APP_OPTS")), help)
    assertEquals(runUnix(Seq("--", "-h")), classpathAndMain :+ "-h")
  }

  test("launcherEnv sets variables that are not set already") {
    assume(!Properties.isWin)
    def run(env: Map[String, String]) = {
      val dir = os.temp.dir()
      try {
        val spec = LauncherSpec("a.Main", Seq("app.jar"), Seq.empty, "APP_OPTS", Seq("MODE" -> "it's prod", "LEVEL" -> "info"))
        os.write(dir / "bin" / "app", Launchers.unix(spec), createFolders = true, perms = "rwxr-xr-x")
        os.write(dir / "jdk" / "bin" / "java", "#!/bin/sh\necho \"$MODE|$LEVEL\"\n", createFolders = true,
          perms = "rwxr-xr-x")
        os.proc("sh", dir / "bin" / "app").call(env = Map("JAVA_HOME" -> (dir / "jdk").toString) ++ env).out.trim()
      } finally os.remove.all(dir)
    }
    assertEquals(run(Map.empty), "it's prod|info")
    assertEquals(run(Map("LEVEL" -> "debug")), "it's prod|debug")
  }

  test("the bundled runtime in jre/ is used before JAVA_HOME") {
    assume(!Properties.isWin)
    assertEquals(runUnix(Seq("x"), bundledRuntime = true), Seq("bundled"))
  }

  test("JVM options come from the config, JAVA_OPTS, -J and -D arguments, in that order") {
    assume(!Properties.isWin)
    assertEquals(
      runUnix(Seq("-J-Xmx2g", "x", "-Dname=my app"), jvmOptions = Seq("-Dname=configured"), javaOpts = "-Xss2m -Da=1"),
      Seq("-Dname=configured", "-Xss2m", "-Da=1", "-Xmx2g", "-Dname=my app") ++ classpathAndMain :+ "x"
    )
  }

  test("configured JVM options and the main class are passed as they are, whatever characters they hold") {
    assume(!Properties.isWin)
    assertEquals(
      runUnix(Seq.empty, jvmOptions = Seq("-Dq=it's", "-Dd=\"x\" $HOME `id`", "-Dspace=a  b")),
      Seq("-Dq=it's", "-Dd=\"x\" $HOME `id`", "-Dspace=a  b") ++ classpathAndMain
    )
  }

  test("-jvm-debug opens a debugger port, arguments after -- go to the application as they are") {
    assume(!Properties.isWin)
    assertEquals(
      runUnix(Seq("-jvm-debug", "5005", "--", "-Dx", "-J-y")),
      Seq("-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005") ++ classpathAndMain ++ Seq("-Dx", "-J-y")
    )
  }

  test("application.ini lines come before the command-line arguments, comments and blank lines are skipped") {
    assume(!Properties.isWin)
    val ini = "# defaults\n-J-Xmx1g\n\n  -Dmode=prod  \nfirst arg\n"
    assertEquals(
      runUnix(Seq("-Dmode=dev", "second"), ini = Some(ini)),
      Seq("-Xmx1g", "-Dmode=prod", "-Dmode=dev") ++ classpathAndMain ++ Seq("first arg", "second")
    )
    assertEquals(runUnix(Seq("x"), ini = Some("# only a comment\n")), classpathAndMain :+ "x")
  }

  test("the Windows launcher handles the same arguments, runs java with an argument file and has CRLF line endings") {
    val script = Launchers.windows(LauncherSpec("a.Main", Seq("app.jar"), Seq("-Dname=my app"), "APP_OPTS", Seq("A" -> "1")))
    assert(script.contains("""set CMD="%JAVA%" "-Dname=my app" %JAVA_OPTS% %APP_OPTS% %JVM_OPTS% @"%ARGS_FILE%" a.Main %APP_ARGS%"""), script)
    assert(script.contains("""del "%ARGS_FILE%""""), script)
    assert(script.contains("""if not defined A set "A=1""""), script)
    assert(script.contains("-java-home"), script)
    assert(script.contains("application.ini"), script)
    assert(script.contains("""if exist "%APP_HOME%\jre\bin\java.exe""""), script)
    assert(script.contains("address=%~2"), script)
    assert(script.split("\n").forall(_.endsWith("\r")), script)
  }

  test("the argument file the Windows launcher writes has the classpath in order") {
    val script = Launchers.windows(LauncherSpec("a.Main", Seq("app.jar", "dep.jar"), Seq.empty, "APP_OPTS", Seq.empty,
      Seq("conf")))
    // what the echo lines write, with CP_HOME (the package path, with forward slashes; no drive letter, as its colon is the classpath separator off Windows) expanded; CRLF, like cmd.exe
    val echo = """^>>?"!ARGS_FILE!" echo (.*)$""".r
    val lines = script.split("\r\n").toSeq.collect { case echo(line) => line.replace("!CP_HOME!", "/My Apps (x86)/app") }
    assertEquals(lines, Seq(
      "-cp \"/My Apps (x86)/app/conf;\\",
      "/My Apps (x86)/app/lib/app.jar;\\",
      "/My Apps (x86)/app/lib/dep.jar\""
    ))
    // java on this OS splits the classpath at its own separator, so check with that one
    val parsed = RealJava.parse(lines.map(_.replace(";", java.io.File.pathSeparator)).mkString("", "\r\n", "\r\n"))
    assertEquals(parsed.classpath, Seq("/My Apps (x86)/app/conf", "/My Apps (x86)/app/lib/app.jar",
      "/My Apps (x86)/app/lib/dep.jar"))
  }

  test("the Unix launcher passes shellcheck") {
    val shellcheck = sys.env.getOrElse("PATH", "").split(java.io.File.pathSeparator).map(os.Path(_) / "shellcheck")
      .find(os.isFile(_))
    assume(shellcheck.isDefined, "shellcheck is not installed")
    val script = os.temp(Launchers.unix(LauncherSpec("a.Main", Seq("app.jar"), Seq("-Dname=my app", "it's"), "APP_OPTS", Seq("A" -> "it's"))), suffix = ".sh")
    val result = os.proc(shellcheck.get, "-s", "sh", script).call(check = false, mergeErrIntoOut = true)
    assertEquals(result.exitCode, 0, result.out.text())
  }

  test("shell and batch quoting") {
    assertEquals(Launchers.shellQuote("-Xmx1g"), "-Xmx1g")
    assertEquals(Launchers.shellQuote("it's"), """'it'"'"'s'""")
    assertEquals(Launchers.shellQuote(""), "''")
    assertEquals(Launchers.batchQuote("-Xmx1g"), "-Xmx1g")
    assertEquals(Launchers.batchQuote("a b%"), "\"a b%%\"")
  }
}
