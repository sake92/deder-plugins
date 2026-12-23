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

  def normalize(moduleId: String, config: Header.HeaderPluginConfig): ResolvedHeaderConfig = {
    val defaults = config.defaults
    val module = Option(config.modules.get(moduleId))
    def pick[A](f: Header.ModuleOverride => A | Null, default: => A | Null): Option[A] =
      module.flatMap(m => Option(f(m))).orElse(Option(default)).map(_.asInstanceOf[A])
    def text(f: Header.ModuleOverride => String | Null, default: String | Null): Option[String] =
      pick(f, default).map(_.trim).filter(_.nonEmpty)

    ResolvedHeaderConfig(
      enabled = pick(_.enabled, java.lang.Boolean.valueOf(defaults.enabled)).forall(_.booleanValue),
      license = text(_.license, defaults.license),
      copyrightOwner = text(_.copyrightOwner, defaults.copyrightOwner),
      copyrightYear = text(_.copyrightYear, defaults.copyrightYear),
      spdx = pick(_.spdx, java.lang.Boolean.valueOf(defaults.spdx)).exists(_.booleanValue),
      text = text(_.text, defaults.text),
      commentStyle = pick(_.commentStyle, defaults.commentStyle) match {
        case Some(Header.CommentStyle.LINE) => CommentStyle.Line
        case _                              => CommentStyle.Block
      },
      excludes = pick(_.excludes, defaults.excludes).map(_.asScala.toSeq).getOrElse(Seq.empty)
    )
  }
}
