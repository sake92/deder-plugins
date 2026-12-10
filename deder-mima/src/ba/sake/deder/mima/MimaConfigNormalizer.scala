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
    val defaults = config.defaults
    val module = Option(config.modules.get(moduleId))
    def pick[A](f: Mima.ModuleOverride => A | Null, default: => A): A =
      module.flatMap(m => Option(f(m))).map(_.asInstanceOf[A]).getOrElse(default)

    ResolvedMimaConfig(
      enabled = pick(_.enabled, java.lang.Boolean.valueOf(defaults.enabled)).booleanValue,
      previousVersions = pick(_.previousVersions, defaults.previousVersions).asScala.toSeq.distinct,
      previousArtifacts = pick(_.previousArtifacts, defaults.previousArtifacts).asScala.toSeq.distinct,
      checkDirection = pick(_.checkDirection, defaults.checkDirection),
      binaryIssueFilters = filters(pick(_.binaryIssueFilters, defaults.binaryIssueFilters)),
      backwardIssueFilters = versionedFilters(pick(_.backwardIssueFilters, defaults.backwardIssueFilters)),
      forwardIssueFilters = versionedFilters(pick(_.forwardIssueFilters, defaults.forwardIssueFilters)),
      excludeAnnotations = pick(_.excludeAnnotations, defaults.excludeAnnotations).asScala.toSeq,
      reportSignatureProblems =
        pick(_.reportSignatureProblems, java.lang.Boolean.valueOf(defaults.reportSignatureProblems)).booleanValue
    )
  }

  private def filters(list: java.util.List[Mima.ProblemFilter]): Seq[ProblemFilterSpec] =
    list.asScala.toSeq.map(f => ProblemFilterSpec(f.problem, f.name))

  private def versionedFilters(
      map: java.util.Map[String, java.util.List[Mima.ProblemFilter]]
  ): Map[String, Seq[ProblemFilterSpec]] =
    map.asScala.toMap.map((version, list) => version -> filters(list))
}
