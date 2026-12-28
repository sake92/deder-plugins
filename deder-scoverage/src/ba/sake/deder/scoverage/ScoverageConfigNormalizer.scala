package ba.sake.deder.scoverage

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugins.Scoverage

final case class ResolvedScoverageConfig(
    enabled: Boolean,
    scoverageVersion: String,
    excludedPackages: Seq[String],
    excludedFiles: Seq[String],
    minimumStatementCoverage: Double,
    minimumBranchCoverage: Double
)

object ScoverageConfigNormalizer {

  def normalize(moduleId: String, config: Scoverage.ScoveragePluginConfig): ResolvedScoverageConfig = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)

    ResolvedScoverageConfig(
      enabled = module.enabled,
      scoverageVersion = module.scoverageVersion,
      excludedPackages = module.excludedPackages.asScala.toSeq,
      excludedFiles = module.excludedFiles.asScala.toSeq,
      minimumStatementCoverage = module.minimumStatementCoverage,
      minimumBranchCoverage = module.minimumBranchCoverage
    )
  }
}
