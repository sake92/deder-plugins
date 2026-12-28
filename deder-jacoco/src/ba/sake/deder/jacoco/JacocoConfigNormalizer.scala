package ba.sake.deder.jacoco

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugins.Jacoco

final case class ResolvedJacocoConfig(
    enabled: Boolean,
    includes: Seq[String],
    excludes: Seq[String],
    minimumLineCoverage: Double,
    minimumBranchCoverage: Double,
    minimumInstructionCoverage: Double
)

object JacocoConfigNormalizer {

  def normalize(moduleId: String, config: Jacoco.JacocoPluginConfig): ResolvedJacocoConfig = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)

    ResolvedJacocoConfig(
      enabled = module.enabled,
      includes = module.includes.asScala.toSeq,
      excludes = module.excludes.asScala.toSeq,
      minimumLineCoverage = module.minimumLineCoverage,
      minimumBranchCoverage = module.minimumBranchCoverage,
      minimumInstructionCoverage = module.minimumInstructionCoverage
    )
  }
}
