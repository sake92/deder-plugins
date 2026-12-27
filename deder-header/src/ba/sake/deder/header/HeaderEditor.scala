package ba.sake.deder.header

/** Adds or replaces the header comment at the top of a source file. */
final class HeaderEditor private (style: CommentStyle, val comment: String) {

  /** The file content with the header, or None when the file already starts with it. A leading comment of the same
    * style is replaced when it looks like an old header, see [[isHeader]]. A byte order mark and a shebang line stay
    * first. Line endings are kept.
    */
  def update(content: String): Option[String] =
    if content.startsWith(HeaderEditor.ByteOrderMark) then
      updateText(content.stripPrefix(HeaderEditor.ByteOrderMark)).map(HeaderEditor.ByteOrderMark + _)
    else updateText(content)

  private def updateText(content: String): Option[String] = {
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

  /** Length of the old header `text` starts with, 0 if there is none. */
  private def existingHeaderLength(text: String): Int = {
    val length = leadingCommentLength(text)
    if isHeader(text.take(length)) then length else 0
  }

  /** Whether a comment is an old header, and not e.g. a description of the code: it has a phrase of a copyright or
    * license notice, or the same first line as the new header (for custom texts without such a phrase).
    */
  private def isHeader(oldComment: String): Boolean = {
    val lines = HeaderEditor.textLines(oldComment)
    val text = lines.mkString(" ").toLowerCase(java.util.Locale.ROOT)
    HeaderEditor.NoticePhrases.exists(text.contains) ||
    lines.headOption.exists(HeaderEditor.textLines(comment).headOption.contains)
  }

  /** Length of the comment `text` starts with, if it has this editor's style. */
  private def leadingCommentLength(text: String): Int = style match {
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

  private val ByteOrderMark = "\uFEFF"

  /** Lowercase phrases found in copyright lines and license notices, but hardly in comments about code. */
  private[header] val NoticePhrases = Seq(
    "copyright",
    "\u00a9",
    "all rights reserved",
    "spdx-license-identifier",
    "licensed under",
    "permission is hereby granted",
    "redistribution and use in source and binary forms",
    "subject to the terms of the",
    "this program is free software"
  )

  /** The non-empty lines of a comment, without comment markers. */
  private def textLines(comment: String): Seq[String] =
    comment.linesIterator.map(_.trim.dropWhile("/*".contains(_)).stripSuffix("*/").trim).filter(_.nonEmpty).toSeq

  private val LeadingBlankLines = "^(?:[ \t]*\n)+".r

  def apply(style: CommentStyle, headerText: String): Either[String, HeaderEditor] = {
    val lines = headerText.replace("\r\n", "\n").split("\n", -1).toSeq.map(_.stripTrailing)
    style match {
      case CommentStyle.Block =>
        if headerText.contains("*/") then Left("the header text contains */, which ends a block comment")
        else if headerText.contains("/*") then
          Left("""the header text contains /*, which starts a nested comment in Scala; use commentStyle = "line"""")
        else {
          val inner = lines.map(l => if l.isEmpty then " *" else s" * $l")
          Right(new HeaderEditor(style, ("/*" +: inner :+ " */").mkString("\n")))
        }
      case CommentStyle.Line =>
        Right(new HeaderEditor(style, lines.map(l => if l.isEmpty then "//" else s"// $l").mkString("\n")))
    }
  }
}
