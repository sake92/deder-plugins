package ba.sake.deder.japicmp

import java.io.File

/** One side of a comparison. The JARs can also be on the classpath. */
private[japicmp] case class ApiSide(jars: Seq[os.Path], classpath: Seq[os.Path])

/** @param semver
  *   the version change japicmp suggests: "1.0.0" for major, "0.1.0" for minor, "0.0.1" for patch. Patch can mean no
  *   changes at all, and also small additions, e.g. a new method of a class
  * @param incompatibility
  *   the forbidden changes, if the settings forbid any that were found
  */
private[japicmp] case class RunResult(semver: String, incompatibility: Option[String])

/** Runs japicmp's own command line tool in its own JVM and writes its reports to a directory. */
private[japicmp] object JapicmpRun {

  val HtmlReport = "japicmp.html"
  val XmlReport = "japicmp.xml"
  val MarkdownReport = "japicmp.md"
  val TextReport = "japicmp.diff"

  def dependency(version: String): String = s"com.github.siom79.japicmp:japicmp:$version"

  /** japicmp prints either text or Markdown, so it runs twice. Only the second run looks for forbidden changes: then
    * the reports are already written, and an error of the first run is a real one.
    */
  def run(
      toolClasspath: Seq[os.Path],
      oldSide: ApiSide,
      newSide: ApiSide,
      settings: JapicmpSettings,
      out: os.Path,
      debug: String => Unit = _ => ()
  ): RunResult = {
    val compare = Seq(
      (os.Path(sys.props("java.home")) / "bin" / "java").toString,
      "-cp",
      joinPath(toolClasspath),
      "japicmp.JApiCmp"
    ) ++ options(oldSide, newSide, settings)

    def exec(args: Seq[String], stdout: os.Path): Option[String] = {
      val command = compare ++ args
      debug(s"Running ${command.mkString(" ")}")
      val result =
        os.proc(command).call(cwd = out, stdin = "", stdout = stdout, stderr = os.Pipe, check = false, timeout = 600000)
      val stderr = result.err.text().trim
      stderr.linesIterator.foreach(debug)
      Option.when(result.exitCode != 0)(errorOf(stderr, result.exitCode))
    }

    exec(Seq("--html-file", (out / HtmlReport).toString, "--xml-file", (out / XmlReport).toString), out / TextReport)
      .foreach(error => throw RuntimeException(s"japicmp failed: ${withHint(error)}"))
    val failOptions = failureOptions(settings)
    val incompatibility = exec("--markdown" +: failOptions, out / MarkdownReport)
    if failOptions.isEmpty then incompatibility.foreach(error => throw RuntimeException(s"japicmp failed: $error"))
    RunResult(semverOf(os.read(out / XmlReport)), incompatibility)
  }

  private[japicmp] def options(oldSide: ApiSide, newSide: ApiSide, settings: JapicmpSettings): Seq[String] = {
    def list(option: String, elements: Seq[String]): Seq[String] =
      if elements.isEmpty then Seq.empty else Seq(option, elements.mkString(";"))
    def flag(option: String, set: Boolean): Seq[String] = Option.when(set)(option).toSeq
    // The JARs too: japicmp does not find the classes of a JAR by itself when only some of them are compared
    def classpath(side: ApiSide): String = joinPath((side.jars ++ side.classpath).distinct)
    list("--old", oldSide.jars.map(_.toString)) ++
      list("--new", newSide.jars.map(_.toString)) ++
      Seq("--old-classpath", classpath(oldSide), "--new-classpath", classpath(newSide)) ++
      Seq("-a", settings.accessModifier) ++
      list("--include", settings.includes) ++
      list("--exclude", settings.excludes) ++
      flag("--only-modified", settings.onlyModified) ++
      flag("--ignore-missing-classes", settings.ignoreMissingClasses) ++
      Seq("--report-only-filename")
  }

  private def failureOptions(settings: JapicmpSettings): Seq[String] =
    Seq(
      "--error-on-binary-incompatibility" -> settings.failOnBinaryIncompatibility,
      "--error-on-source-incompatibility" -> settings.failOnSourceIncompatibility,
      "--error-on-semantic-incompatibility" -> settings.failOnSemverIncompatibility
    ).collect { case (option, true) => option }

  private def errorOf(stderr: String, exitCode: Int): String =
    stderr.linesIterator
      .collectFirst { case s"E: $message" => message }
      .orElse(stderr.linesIterator.find(_.nonEmpty))
      .getOrElse(s"exit code $exitCode")

  private def withHint(error: String): String =
    if error.contains("--ignore-missing-classes") then s"$error In the plugin config: `ignoreMissingClasses = true`."
    else error

  private val SemverAttribute = """\bsemanticVersioning="([^"]*)"""".r

  private[japicmp] def semverOf(xml: String): String =
    SemverAttribute.findFirstMatchIn(xml).map(_.group(1)).getOrElse("n.a.")

  private def joinPath(paths: Seq[os.Path]): String = paths.map(_.toString).mkString(File.pathSeparator)
}
