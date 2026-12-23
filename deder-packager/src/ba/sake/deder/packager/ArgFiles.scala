package ba.sake.deder.packager

/** Argument files for the `java` launcher (`java @file`, JDK 9 and newer): one argument per line, readable when
  * debugging which arguments Java gets.
  *
  * Relative paths in an argument file are relative to the current directory, not to the file, so only files with
  * absolute paths can be made ahead of time.
  */
object ArgFiles {

  /** The file's text: one argument per line, a classpath one entry per line (joined with `separator`). */
  def render(jvmOptions: Seq[String], classpath: Seq[String], separator: String, mainClass: String): String =
    (jvmOptions.map(quote) ++ Seq("-cp", classpathArg(classpath, separator), quote(mainClass))).mkString("", "\n", "\n")

  /** A quoted classpath, one entry per line: a `\` at the end of a line inside quotes joins it with the next line,
    * without that line's leading spaces.
    */
  def classpathArg(entries: Seq[String], separator: String): String =
    entries.map(escape).mkString("\"", s"$separator\\\n  ", "\"")

  /** Quotes an argument when it needs it: inside quotes a backslash escapes the next character. */
  def quote(arg: String): String =
    if arg.nonEmpty && !arg.exists(c => c.isWhitespace || "\"'\\#".contains(c)) then arg
    else "\"" + escape(arg) + "\""

  private def escape(arg: String): String =
    arg.flatMap {
      case '\\' => "\\\\"
      case '"'  => "\\\""
      case '\n' => "\\n"
      case '\r' => "\\r"
      case '\t' => "\\t"
      case '\f' => "\\f"
      case c    => c.toString
    }
}
