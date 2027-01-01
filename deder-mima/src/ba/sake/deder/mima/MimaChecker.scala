package ba.sake.deder.mima

import com.typesafe.tools.mima.core.{
  DederProblemReporting,
  IncompatibleSignatureProblem,
  Problem,
  ProblemFilters,
  ProblemRef
}
import com.typesafe.tools.mima.core.util.log.Logging
import com.typesafe.tools.mima.lib.MiMaLib

/** A previously published artifact to compare against. `version` is used to select versioned filters. */
final case class PreviousArtifact(label: String, version: String, file: os.Path)

final case class ReportedProblem(direction: String, description: String, filterSuggestion: String)

final case class ArtifactReport(previous: PreviousArtifact, problems: Seq[ReportedProblem], filteredCount: Int)

/** Runs MiMa in-process. Independent of Deder so it can be unit tested on plain class directories. */
object MimaChecker {

  private type Filter = Problem => Boolean

  def check(
      classpath: Seq[os.Path],
      current: os.Path,
      previous: Seq[PreviousArtifact],
      config: ResolvedMimaConfig,
      warn: String => Unit = _ => ()
  ): Seq[ArtifactReport] = {
    val signatureFilter: Seq[Filter] =
      if config.reportSignatureProblems then Seq.empty
      else Seq(ProblemFilters.exclude[IncompatibleSignatureProblem]("*"))
    val binaryFilters = config.binaryIssueFilters.map(toMimaFilter) ++ signatureFilter
    val backwardFilters = config.backwardIssueFilters.map((v, fs) => v -> fs.map(toMimaFilter))
    val forwardFilters = config.forwardIssueFilters.map((v, fs) => v -> fs.map(toMimaFilter))
    val excludeAnnotations = config.excludeAnnotations.toList

    val lib = new MiMaLib(classpath.map(_.toIO), new WarnLogging(warn))
    previous.map { prev =>
      val backward =
        if config.checksBackward then lib.collectProblems(prev.file.toIO, current.toIO, excludeAnnotations)
        else Nil
      val forward =
        if config.checksForward then lib.collectProblems(current.toIO, prev.file.toIO, excludeAnnotations)
        else Nil
      val backwardReported =
        backward.filter(DederProblemReporting.isReported(prev.version, binaryFilters, backwardFilters))
      val forwardReported =
        forward.filter(DederProblemReporting.isReported(prev.version, binaryFilters, forwardFilters))
      val problems =
        backwardReported.map(p => report("backward", p, "current")) ++
          forwardReported.map(p => report("forward", p, "other"))
      val filteredCount = backward.size + forward.size - problems.size
      ArtifactReport(prev, problems, filteredCount)
    }
  }

  /** Throws IllegalArgumentException for problem types MiMa does not know. */
  def toMimaFilter(spec: ProblemFilterSpec): Problem => Boolean = {
    val problemClass =
      try Class.forName(s"com.typesafe.tools.mima.core.${spec.problem}")
      catch {
        case _: ClassNotFoundException => null
      }
    if problemClass == null || !classOf[ProblemRef].isAssignableFrom(problemClass) then
      throw new IllegalArgumentException(
        s"Unknown MiMa problem type '${spec.problem}' in filter for '${spec.name}'. " +
          "Use the simple class name of a problem, e.g. 'MissingClassProblem', or 'Problem' to match all."
      )
    ProblemFilters.exclude(spec.problem, spec.name)
  }

  private def report(direction: String, problem: Problem, affectedVersion: String): ReportedProblem = {
    val problemType = problem.getClass.getSimpleName
    // Without a type name, which would need the name the user imported the schema with
    val suggestion = s"""new { problem = "$problemType"; name = "${problem.matchName.value}" }"""
    ReportedProblem(direction, problem.description(affectedVersion), suggestion)
  }

  private class WarnLogging(warnFn: String => Unit) extends Logging {
    override def verbose(str: String): Unit = ()
    override def debug(str: String): Unit = ()
    override def warn(str: String): Unit = warnFn(str)
    override def error(str: String): Unit = warnFn(str)
  }
}
