package ba.sake.deder.springboot

import ba.sake.deder.plugins.Springboot
import scala.jdk.CollectionConverters.*

final case class ResolvedSpringBootConfig(
    enabled: Boolean,
    mainClass: Option[String],
    jvmOptions: Seq[String]
)

object SpringBootConfigNormalizer {

  def normalize(moduleId: String, config: Springboot.SpringBootPluginConfig): ResolvedSpringBootConfig = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)

    ResolvedSpringBootConfig(
      enabled = module.enabled,
      mainClass = Option(module.mainClass).map(_.trim).filter(_.nonEmpty),
      jvmOptions = module.jvmOptions.asScala.toSeq.map(_.trim).filter(_.nonEmpty)
    )
  }
}
