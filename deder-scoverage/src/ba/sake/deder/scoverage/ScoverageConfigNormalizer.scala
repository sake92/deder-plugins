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
    val defaults = config.defaults
    val module = Option(config.modules.get(moduleId))
    def pick[A](f: Scoverage.ModuleOverride => A | Null, default: => A): A =
      module.flatMap(m => Option(f(m))).map(_.asInstanceOf[A]).getOrElse(default)

    ResolvedScoverageConfig(
      enabled = pick(_.enabled, java.lang.Boolean.valueOf(defaults.enabled)).booleanValue,
      scoverageVersion = pick(_.scoverageVersion, defaults.scoverageVersion),
      excludedPackages = pick(_.excludedPackages, defaults.excludedPackages).asScala.toSeq,
      excludedFiles = pick(_.excludedFiles, defaults.excludedFiles).asScala.toSeq,
      minimumStatementCoverage = pick(_.minimumStatementCoverage, java.lang.Double.valueOf(defaults.minimumStatementCoverage)).doubleValue,
      minimumBranchCoverage = pick(_.minimumBranchCoverage, java.lang.Double.valueOf(defaults.minimumBranchCoverage)).doubleValue
    )
  }
}
