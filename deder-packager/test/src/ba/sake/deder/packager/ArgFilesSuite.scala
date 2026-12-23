package ba.sake.deder.packager

/** Runs the real `java` launcher on an argument file and reads back what it got. */
object RealJava {

  final case class Parsed(classpath: Seq[String], properties: Map[String, String])

  /** `java @file -XshowSettings:properties -version`: system properties, and the classpath split into entries. */
  def parse(argFileText: String): Parsed = {
    val file = os.temp(argFileText, suffix = ".args")
    try {
      val java = os.Path(System.getProperty("java.home")) / "bin" / "java"
      val out = os.proc(java, s"@$file", "-XshowSettings:properties", "-version")
        .call(mergeErrIntoOut = true, check = false).out.lines()
      val property = """^ {4}(\S+) = (.*)$""".r
      val classpath = out.dropWhile(!_.startsWith("    java.class.path = ")).toList match {
        case first :: rest => first.stripPrefix("    java.class.path = ") +: rest.takeWhile(_.startsWith("        ")).map(_.trim)
        case Nil           => Seq.empty
      }
      Parsed(classpath, out.collect { case property(k, v) => k -> v }.toMap)
    } finally os.remove(file)
  }
}

class ArgFilesSuite extends munit.FunSuite {

  test("java reads back the options, the classpath in order and the main class") {
    val tricky = """-Dt=a b"c\d'e#f"""
    val text = ArgFiles.render(Seq(tricky, "-Dplain=1"), Seq("/x y/a.jar", "/b.jar", "/c"), ":", "a.Main")
    assertEquals(text, "\"-Dt=a b\\\"c\\\\d'e#f\"\n-Dplain=1\n-cp\n\"/x y/a.jar:\\\n  /b.jar:\\\n  /c\"\na.Main\n")
    // the main class is checked by its line above: java stops at -version, so it does not run it
    val parsed = RealJava.parse(text.replace("a.Main\n", ""))
    assertEquals(parsed.properties.get("t"), Some("""a b"c\d'e#f"""))
    assertEquals(parsed.properties.get("plain"), Some("1"))
    assertEquals(parsed.classpath, Seq("/x y/a.jar", "/b.jar", "/c"))
  }

  test("quoting leaves plain arguments alone and escapes backslashes and quotes") {
    assertEquals(ArgFiles.quote("-Xmx1g"), "-Xmx1g")
    assertEquals(ArgFiles.quote(""), "\"\"")
    assertEquals(ArgFiles.quote("""C:\x"""), "\"C:\\\\x\"")
    assertEquals(ArgFiles.quote("#x"), "\"#x\"")
  }
}
