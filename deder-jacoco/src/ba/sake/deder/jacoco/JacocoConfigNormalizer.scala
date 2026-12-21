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
    val defaults = config.defaults
    val module = Option(config.modules.get(moduleId))
    def pick[A](f: Jacoco.ModuleOverride => A | Null, default: => A): A =
      module.flatMap(m => Option(f(m))).map(_.asInstanceOf[A]).getOrElse(default)
    def percentage(f: Jacoco.ModuleOverride => java.lang.Double | Null, default: Double): Double =
      pick(f, java.lang.Double.valueOf(default)).doubleValue

    ResolvedJacocoConfig(
      enabled = pick(_.enabled, java.lang.Boolean.valueOf(defaults.enabled)).booleanValue,
      includes = pick(_.includes, defaults.includes).asScala.toSeq,
      excludes = pick(_.excludes, defaults.excludes).asScala.toSeq,
      minimumLineCoverage = percentage(_.minimumLineCoverage, defaults.minimumLineCoverage),
      minimumBranchCoverage = percentage(_.minimumBranchCoverage, defaults.minimumBranchCoverage),
      minimumInstructionCoverage = percentage(_.minimumInstructionCoverage, defaults.minimumInstructionCoverage)
    )
  }
}
