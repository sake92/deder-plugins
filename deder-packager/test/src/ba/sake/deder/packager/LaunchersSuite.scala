package ba.sake.deder.packager

class LaunchersSuite extends munit.FunSuite {

  test("the Unix launcher lists the JARs in order and passes options before JAVA_OPTS") {
    val script = Launchers.unix("a.Main", Seq("app.jar", "lib-1.0.jar"), Seq("-Xmx1g", "-Dname=my app"))
    assert(script.startsWith("#!/bin/sh\n"), script)
    assert(
      script.contains(
        """exec "$JAVA" -Xmx1g '-Dname=my app' $JAVA_OPTS -cp "$APP_HOME/lib/app.jar:$APP_HOME/lib/lib-1.0.jar" a.Main "$@""""
      ),
      script
    )
  }

  test("the Windows launcher uses a lib wildcard and CRLF line endings") {
    val script = Launchers.windows("a.Main", Seq("-Dname=my app"))
    assert(script.contains("""-cp "%APP_HOME%\lib\*" a.Main %*"""), script)
    assert(script.contains(""""%JAVA%" "-Dname=my app" %JAVA_OPTS%"""), script)
    assert(script.split("\n").forall(_.endsWith("\r")), script)
  }

  test("shell and batch quoting") {
    assertEquals(Launchers.shellQuote("-Xmx1g"), "-Xmx1g")
    assertEquals(Launchers.shellQuote("it's"), """'it'"'"'s'""")
    assertEquals(Launchers.shellQuote(""), "''")
    assertEquals(Launchers.batchQuote("-Xmx1g"), "-Xmx1g")
    assertEquals(Launchers.batchQuote("a b%"), "\"a b%%\"")
  }
}
