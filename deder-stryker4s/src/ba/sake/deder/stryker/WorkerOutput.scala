package ba.sake.deder.stryker

/** The lines [[StrykerWorker]] prints: a kind and a text. The worker uses this too, so only the JDK and the Scala
  * library are available here.
  */
private[stryker] object WorkerOutput {
  val Debug = "debug"
  val Info = "info"
  val Warn = "warn"
  val Error = "error"

  /** Asks the plugin to compile the mutated sources, and to answer with [[CompileErrors]] on the worker's stdin. */
  val Compile = "compile"

  /** The mutation score, or why the run failed: one line. */
  val Result = "result"

  /** The mutation score is below the `break` threshold. */
  val BelowBreakExitCode = 2

  private val Line = """\[stryker4s-(\w+)\] ?(.*)""".r

  def format(kind: String, text: String): String =
    text.linesIterator.map(line => s"[stryker4s-$kind] $line").mkString("\n")

  /** Other lines, e.g. warnings of the JVM, are debug output. */
  def parse(line: String): (String, String) = line match {
    case Line(kind, text) => (kind, text)
    case other            => (Debug, other)
  }
}
