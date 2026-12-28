package ba.sake.deder.mima

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugins.Mima

final case class ProblemFilterSpec(problem: String, name: String)

final case class ResolvedMimaConfig(
    enabled: Boolean,
    previousVersions: Seq[String],
    previousArtifacts: Seq[String],
    checkDirection: Mima.CheckDirection,
    binaryIssueFilters: Seq[ProblemFilterSpec],
    backwardIssueFilters: Map[String, Seq[ProblemFilterSpec]],
    forwardIssueFilters: Map[String, Seq[ProblemFilterSpec]],
    excludeAnnotations: Seq[String],
    reportSignatureProblems: Boolean
) {
  def checksBackward: Boolean = checkDirection != Mima.CheckDirection.FORWARD
  def checksForward: Boolean = checkDirection != Mima.CheckDirection.BACKWARD
}

object MimaConfigNormalizer {

  def normalize(moduleId: String, config: Mima.MimaPluginConfig): ResolvedMimaConfig = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)

    ResolvedMimaConfig(
      enabled = module.enabled,
      previousVersions = module.previousVersions.asScala.toSeq.distinct,
      previousArtifacts = module.previousArtifacts.asScala.toSeq.distinct,
      checkDirection = module.checkDirection,
      binaryIssueFilters = filters(module.binaryIssueFilters),
      backwardIssueFilters = versionedFilters(module.backwardIssueFilters),
      forwardIssueFilters = versionedFilters(module.forwardIssueFilters),
      excludeAnnotations = module.excludeAnnotations.asScala.toSeq,
      reportSignatureProblems = module.reportSignatureProblems
    )
  }

  private def filters(list: java.util.List[Mima.ProblemFilter]): Seq[ProblemFilterSpec] =
    list.asScala.toSeq.map(f => ProblemFilterSpec(f.problem, f.name))

  private def versionedFilters(
      map: java.util.Map[String, java.util.List[Mima.ProblemFilter]]
  ): Map[String, Seq[ProblemFilterSpec]] =
    map.asScala.toMap.map((version, list) => version -> filters(list))
}
