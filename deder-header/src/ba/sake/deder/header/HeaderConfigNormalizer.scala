package ba.sake.deder.header

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugins.Header

enum CommentStyle {
  case Block, Line
}

final case class ResolvedHeaderConfig(
    enabled: Boolean,
    license: Option[String],
    copyrightOwner: Option[String],
    copyrightYear: Option[String],
    spdx: Boolean,
    text: Option[String],
    commentStyle: CommentStyle,
    excludes: Seq[String]
) {

  /** The header text, without comment delimiters, or why it cannot be made. */
  def headerText: Either[String, String] =
    text match {
      case Some(custom) => Right(custom)
      case None         =>
        license match {
          case None     => Left("set license or text")
          case Some(id) =>
            if copyrightYear.nonEmpty && copyrightOwner.isEmpty then Left("copyrightYear needs copyrightOwner")
            else if spdx then Right(withCopyright("Copyright", s"SPDX-License-Identifier: $id"))
            else
              Licenses.builtIn.get(id) match {
                case Some(notice) => Right(withCopyright(notice.copyrightPrefix, notice.text))
                case None         =>
                  val known = Licenses.builtIn.keys.toSeq.sorted.mkString(", ")
                  Left(s"no built-in notice for license $id; use one of $known, or set spdx = true or text")
              }
        }
    }

  private def withCopyright(prefix: String, body: String): String =
    copyrightOwner match {
      case Some(owner) => (Seq(prefix) ++ copyrightYear ++ Seq(owner)).mkString(" ") + "\n\n" + body
      case None        => body
    }
}

object HeaderConfigNormalizer {

  private val LeadingBlankLines = "\\A(?:[ \\t]*\\R)+".r

  /** The settings of a module. Pkl has already merged `defaults` into the entries of `modules`. */
  def normalize(moduleId: String, config: Header.HeaderPluginConfig): ResolvedHeaderConfig = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)
    def text(value: String | Null): Option[String] =
      Option(value).map(_.trim).filter(_.nonEmpty)

    ResolvedHeaderConfig(
      enabled = module.enabled,
      license = text(module.license),
      copyrightOwner = text(module.copyrightOwner),
      copyrightYear = text(module.copyrightYear),
      spdx = module.spdx,
      // As is, except for blank lines around it, e.g. the last newline of a file: the first line can be indented
      text = Option(module.text).map(LeadingBlankLines.replaceFirstIn(_, "").stripTrailing).filter(_.nonEmpty),
      commentStyle = module.commentStyle match {
        case Header.CommentStyle.LINE  => CommentStyle.Line
        case Header.CommentStyle.BLOCK => CommentStyle.Block
      },
      excludes = module.excludes.asScala.toSeq
    )
  }
}
