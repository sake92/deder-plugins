package ba.sake.deder.sourcegen

import ba.sake.deder.config.DederProject.DederModule
import ba.sake.deder.plugins.Sourcegen
import scala.jdk.CollectionConverters.*

case class ResolvedModuleConfig(
    enabled: Boolean,
    deps: Seq[String],
    scriptsDir: String,
    scalaVersion: Option[String],
    outputSourceSet: String,
    extra: Map[String, String]
)

object SourcegenConfigNormalizer:

  def normalize(module: DederModule, config: Sourcegen.SourcegenPluginConfig): ResolvedModuleConfig =
    val defaults = config.defaults
    val moduleConfig = Option(config.modules.get(module.id)).getOrElse(defaults)

    ResolvedModuleConfig(
      enabled = moduleConfig.enabled,
      deps = moduleConfig.deps.asScala.toSeq,
      scriptsDir = Option(moduleConfig.scriptsDir).filter(_.nonEmpty).getOrElse(defaults.scriptsDir),
      scalaVersion = Option(moduleConfig.scalaVersion),
      outputSourceSet = Option(moduleConfig.outputSourceSet).filter(_.nonEmpty).getOrElse(defaults.outputSourceSet),
      extra = moduleConfig.extra.asScala.toMap
    )
