package ba.sake.deder.javaformat

import java.util.concurrent.Semaphore

/** Runs a formatter in its own JVM: it uses javac internals, which need `--add-exports`.
  * @param workDir
  *   for the file with the arguments
  */
private[javaformat] class FormatterRun(
    settings: JavaFormatSettings,
    classpath: Seq[os.Path],
    projectRoot: os.Path,
    workDir: os.Path
) {

  /** The files that are not formatted. Does not change them.
    * @throws RuntimeException
    *   when the formatter fails, e.g. for a file with a syntax error
    */
  def check(files: Seq[os.Path]): Seq[os.Path] =
    // Without --set-exit-if-changed, so a non-zero exit code always means an error
    run("--dry-run", files).linesIterator.filter(_.nonEmpty).map(os.Path(_, projectRoot)).toSeq

  /** Formats the files and returns those that changed.
    * @throws RuntimeException
    *   when the formatter fails, e.g. for a file with a syntax error. The other files are formatted.
    */
  def format(files: Seq[os.Path]): Seq[os.Path] = {
    val before = files.map(file => file -> os.read.bytes(file))
    run("--replace", files)
    before.collect { case (file, bytes) if !java.util.Arrays.equals(bytes, os.read.bytes(file)) => file }
  }

  private def run(mode: String, files: Seq[os.Path]): String = {
    val argsFile = workDir / "files.txt"
    val command = Seq((os.Path(sys.props("java.home")) / "bin" / "java").toString) ++
      FormatterRun.jvmOptions ++
      Seq("-cp", classpath.mkString(java.io.File.pathSeparator), settings.formatter.mainClass) ++
      settings.options ++
      // Options after the first file are taken as files
      (mode +: FormatterRun.fileArguments(files.map(_.relativeTo(projectRoot).toString), argsFile))
    FormatterRun.running.acquire()
    val result =
      try
        os.proc(command)
          .call(cwd = projectRoot, stdout = os.Pipe, stderr = os.Pipe, check = false, timeout = 600000)
      finally FormatterRun.running.release()
    if result.exitCode != 0 then {
      val error = FormatterRun.withoutStackTrace(result.err.text())
      throw RuntimeException(
        s"${settings.dependency} failed:\n${if error.isEmpty then s"exit code ${result.exitCode}" else error}"
      )
    }
    result.out.text()
  }
}

private[javaformat] object FormatterRun {

  /** Modules run at the same time, and each formatter already uses all CPU cores. */
  private val running = Semaphore(math.max(1, Runtime.getRuntime.availableProcessors / 2))

  private val jvmOptions =
    Seq("api", "code", "file", "parser", "tree", "util")
      .map(p => s"--add-exports=jdk.compiler/com.sun.tools.javac.$p=ALL-UNNAMED") ++
      Seq("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")

  /** The formatter's errors. It prints a long stack trace when it crashes on a file. */
  def withoutStackTrace(stderr: String): String =
    stderr.linesIterator.filterNot(_.matches("\t(at |\\.\\.\\. ).*")).mkString("\n").trim

  /** The files as arguments: in `argsFile`, as there can be too many for a command line. The formatter splits that file
    * at whitespace, so paths with whitespace are arguments themselves.
    */
  def fileArguments(paths: Seq[String], argsFile: os.Path): Seq[String] = {
    val (withSpaces, plain) = paths.partition(_.exists(_.isWhitespace))
    os.write.over(argsFile, plain.mkString("", "\n", "\n"), createFolders = true)
    if plain.isEmpty then withSpaces else s"@$argsFile" +: withSpaces
  }
}
