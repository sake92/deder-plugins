package ba.sake.deder.stryker

import com.typesafe.config.{ConfigFactory, ConfigRenderOptions, ConfigValueFactory}
import fs2.io.file.Path
import scala.jdk.CollectionConverters.*
import stryker4s.model.CompilerErrMsg

/** A compile error in mutated sources. The line starts at 1, `offset` is in characters from the start of the file. */
private[stryker] final case class CompileError(
    message: String,
    file: Option[String],
    line: Option[Int],
    offset: Option[Int]
) {

  /** Stryker4s removes the mutant at this position. It needs the path relative to the mutated sources. */
  def toStryker(mutatedDir: Path): CompilerErrMsg = {
    val path = file.map(Path(_)).map(p => if p.startsWith(mutatedDir) then mutatedDir.relativize(p) else p)
    CompilerErrMsg(message, path.fold("")(_.toString), line.getOrElse(0), offset)
  }
}

/** The plugin's answer to [[WorkerOutput.Compile]]: the errors as one line of JSON, none if everything compiled.
  *
  * The worker uses this too, so only the JDK, the Scala library and Stryker4s' dependencies are available here.
  */
private[stryker] object CompileErrors {

  def render(errors: Seq[CompileError]): String = {
    val values = errors.map { e =>
      val required = Map[String, Any]("message" -> e.message)
      (required ++ e.file.map("file" -> _) ++ e.line.map("line" -> _) ++ e.offset.map("offset" -> _)).asJava
    }
    ConfigValueFactory.fromAnyRef(Map("errors" -> values.asJava).asJava).render(ConfigRenderOptions.concise())
  }

  def parse(line: String): Seq[CompileError] =
    ConfigFactory.parseString(line).getConfigList("errors").asScala.toSeq.map { e =>
      CompileError(
        message = e.getString("message"),
        file = Option.when(e.hasPath("file"))(e.getString("file")),
        line = Option.when(e.hasPath("line"))(e.getInt("line")),
        offset = Option.when(e.hasPath("offset"))(e.getInt("offset"))
      )
    }
}
