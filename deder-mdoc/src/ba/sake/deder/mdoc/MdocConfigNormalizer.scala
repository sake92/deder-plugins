package ba.sake.deder.mdoc

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugins.Mdoc

final case class ResolvedMdocConfig(
    enabled: Boolean,
    mdocVersion: String,
    input: String,
    output: Option[String],
    variables: Map[String, String],
    scalacOptions: Seq[String],
    jvmOptions: Seq[String],
    extraArgs: Seq[String]
)

object MdocConfigNormalizer {

  def normalize(moduleId: String, config: Mdoc.MdocPluginConfig): ResolvedMdocConfig = {
    val defaults = config.defaults
    val module = Option(config.modules.get(moduleId))
    def pick[A](f: Mdoc.ModuleOverride => A | Null, default: => A): A =
      module.flatMap(m => Option(f(m))).map(_.asInstanceOf[A]).getOrElse(default)

    ResolvedMdocConfig(
      enabled = pick(_.enabled, java.lang.Boolean.valueOf(defaults.enabled)).booleanValue,
      mdocVersion = pick(_.mdocVersion, defaults.mdocVersion),
      input = pick(_.input, defaults.input),
      output = Option(pick(_.output, defaults.output)),
      variables = defaults.variables.asScala.toMap ++ module.map(_.variables.asScala.toMap).getOrElse(Map.empty),
      scalacOptions = defaults.scalacOptions.asScala.toSeq ++ module.map(_.scalacOptions.asScala.toSeq).getOrElse(Nil),
      jvmOptions = defaults.jvmOptions.asScala.toSeq ++ module.map(_.jvmOptions.asScala.toSeq).getOrElse(Nil),
      extraArgs = defaults.extraArgs.asScala.toSeq ++ module.map(_.extraArgs.asScala.toSeq).getOrElse(Nil)
    )
  }
}
