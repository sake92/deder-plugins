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
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)

    ResolvedMdocConfig(
      enabled = module.enabled,
      mdocVersion = module.mdocVersion,
      input = module.input,
      output = Option(module.output),
      variables = module.variables.asScala.toMap,
      scalacOptions = module.scalacOptions.asScala.toSeq,
      jvmOptions = module.jvmOptions.asScala.toSeq,
      extraArgs = module.extraArgs.asScala.toSeq
    )
  }
}
