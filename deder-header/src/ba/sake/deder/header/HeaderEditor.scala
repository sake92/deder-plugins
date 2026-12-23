package ba.sake.deder.header

/** Adds or replaces the header comment at the top of a source file. */
final class HeaderEditor private (style: CommentStyle, val comment: String) {

  /** The file content with the header, or None when the file already starts with it. A leading comment of the same
    * style is taken to be an old header and replaced. A shebang line stays first. Line endings are kept.
    */
  def update(content: String): Option[String] = {
    val newline = if content.contains("\r\n") then "\r\n" else "\n"
    val text = content.replace("\r\n", "\n")
    val (shebang, rest) =
      if text.startsWith("#!") then {
        val end = text.indexOf('\n')
        if end < 0 then (text + "\n", "") else text.splitAt(end + 1)
      } else ("", text)

    if rest == comment || rest.startsWith(comment + "\n") then None
    else {
      val body = HeaderEditor.LeadingBlankLines.replaceFirstIn(rest.drop(existingHeaderLength(rest)), "")
      val updated = shebang + comment + "\n" + (if body.isEmpty then "" else "\n" + body)
      Some(updated.replace("\n", newline))
    }
  }

  /** Length of the comment `text` starts with, if it has this editor's style. */
  private def existingHeaderLength(text: String): Int = style match {
    case CommentStyle.Block =>
      // `/**` starts a Scaladoc or Javadoc comment, which is not a header
      if text.startsWith("/*") && !text.startsWith("/**") || text.startsWith("/**/") then {
        val end = text.indexOf("*/", 2)
        if end < 0 then 0 else end + 2
      } else 0
    case CommentStyle.Line =>
      // `//>` starts a Scala CLI using directive, which is not a header
      val lines = text.linesWithSeparators.takeWhile { l =>
        val t = l.stripLeading
        t.startsWith("//") && !t.startsWith("//>")
      }
      lines.map(_.length).sum
  }
}

object HeaderEditor {

  private val LeadingBlankLines = "^(?:[ \t]*\n)+".r

  def apply(style: CommentStyle, headerText: String): Either[String, HeaderEditor] = {
    val lines = headerText.replace("\r\n", "\n").split("\n", -1).toSeq.map(_.stripTrailing)
    style match {
      case CommentStyle.Block =>
        if headerText.contains("*/") then Left("the header text contains */, which ends a block comment")
        else {
          val inner = lines.map(l => if l.isEmpty then " *" else s" * $l")
          Right(new HeaderEditor(style, ("/*" +: inner :+ " */").mkString("\n")))
        }
      case CommentStyle.Line =>
        Right(new HeaderEditor(style, lines.map(l => if l.isEmpty then "//" else s"// $l").mkString("\n")))
    }
  }
}
