package ba.sake.deder.buildinfo

import ba.sake.deder.plugins.Buildinfo
import scala.jdk.CollectionConverters.*

final case class ResolvedBuildInfoConfig(
    enabled: Boolean,
    packageName: Option[String],
    objectName: String,
    includeGitHash: Boolean,
    includeTimestamp: Boolean,
    extra: Map[String, String],
    scalaVersion: Option[String],
    generateSource: Boolean = true,
    propertiesFile: Option[os.SubPath] = None
)

object BuildInfoConfigNormalizer {

  def normalize(
      moduleId: String,
      moduleType: String,
      scalaVersion: Option[String],
      config: Buildinfo.BuildInfoPluginConfig
  ): ResolvedBuildInfoConfig = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)

    ResolvedBuildInfoConfig(
      enabled = module.enabled,
      packageName = trimToOption(module.packageName),
      objectName = trimToOption(module.objectName).getOrElse(config.defaults.objectName),
      includeGitHash = module.includeGitHash,
      includeTimestamp = module.includeTimestamp,
      extra = module.extra.asScala.toMap.view
        .mapValues(_.trim)
        .toMap
        .filter { case (key, value) => key.trim.nonEmpty && value.nonEmpty },
      scalaVersion = scalaVersion,
      generateSource = module.generateSource,
      propertiesFile = trimToOption(module.propertiesFile).map(resourcePath(moduleId, _))
    )
  }

  private def resourcePath(moduleId: String, path: String): os.SubPath = {
    def invalid = IllegalArgumentException(
      s"build-info plugin config for module $moduleId: propertiesFile must be a file path relative to the resources, " +
        s"like com/example/build-info.properties, but is '$path'"
    )
    val subPath =
      try os.SubPath(path)
      catch { case _: IllegalArgumentException => throw invalid }
    if subPath.segments.isEmpty || path.endsWith("/") then throw invalid
    subPath
  }

  private def trimToOption(value: String): Option[String] =
    Option(value).map(_.trim).filter(_.nonEmpty)
}
