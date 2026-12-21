package ba.sake.deder.scoverage

import scoverage.domain.Coverage
import scoverage.reporter.{CoberturaXmlWriter, CoverageAggregator, ScoverageHtmlWriter, ScoverageXmlWriter}

/** Coverage of a set of modules, in percent. */
final case class CoverageSummary(
    statementPercent: Double,
    invokedStatements: Int,
    statements: Int,
    branchPercent: Double,
    invokedBranches: Int,
    branches: Int,
    htmlReport: os.Path
) {

  def format(projectRoot: os.Path): String =
    f"Statement coverage: $statementPercent%.2f%% ($invokedStatements/$statements), " +
      f"branch coverage: $branchPercent%.2f%% ($invokedBranches/$branches). " +
      s"Report: ${htmlReport.relativeTo(projectRoot)}"

  /** Why the coverage is too low, if it is. A minimum of 0 is never failed. */
  def belowMinimum(minimumStatementPercent: Double, minimumBranchPercent: Double): Seq[String] =
    Seq(
      Option.when(statementPercent < minimumStatementPercent)(
        f"Statement coverage $statementPercent%.2f%% is below the minimum $minimumStatementPercent%.2f%%"
      ),
      Option.when(branchPercent < minimumBranchPercent)(
        f"Branch coverage $branchPercent%.2f%% is below the minimum $minimumBranchPercent%.2f%%"
      )
    ).flatten
}

object CoverageReport {

  /** Written by the compiler into the data directory: every instrumented statement. */
  val CoverageFileName = "scoverage.coverage"

  /** Deletes measurements of previous test runs, keeping the statement metadata. */
  def cleanMeasurements(dataDir: os.Path): Unit =
    if os.exists(dataDir) then
      os.list(dataDir).filter(_.last.startsWith("scoverage.measurements.")).foreach(os.remove(_))

  /** Reads the coverage data of `modules` and writes `html`, `xml` and `cobertura` reports into `outDir`. */
  def write(modules: Seq[InstrumentedModule], projectRoot: os.Path, outDir: os.Path): CoverageSummary = {
    val coverage = aggregate(modules, projectRoot)
    val sourceDirs = modules.flatMap(_.sourceDirs).distinct.filter(os.exists(_)).map(_.toIO)
    val html = outDir / "html"
    val xml = outDir / "xml"
    val cobertura = outDir / "cobertura"
    Seq(html, xml, cobertura).foreach { dir =>
      os.remove.all(dir)
      os.makeDir.all(dir)
    }
    new ScoverageHtmlWriter(sourceDirs, html.toIO, Some("UTF-8")).write(coverage)
    new ScoverageXmlWriter(sourceDirs, xml.toIO, false, Some("UTF-8")).write(coverage)
    new CoberturaXmlWriter(sourceDirs, cobertura.toIO, Some("UTF-8")).write(coverage)
    summary(coverage, html / "index.html")
  }

  private[scoverage] def aggregate(modules: Seq[InstrumentedModule], projectRoot: os.Path): Coverage = {
    val dataDirs = modules.map(_.dataDir).filter(dir => os.exists(dir / CoverageFileName))
    CoverageAggregator
      .aggregate(dataDirs.map(_.toIO), projectRoot.toIO)
      .getOrElse(throw RuntimeException(s"No coverage data found in ${modules.map(_.dataDir).mkString(", ")}"))
  }

  private[scoverage] def summary(coverage: Coverage, htmlReport: os.Path): CoverageSummary =
    CoverageSummary(
      statementPercent = coverage.statementCoveragePercent,
      invokedStatements = coverage.invokedStatementCount,
      statements = coverage.statementCount,
      branchPercent = coverage.branchCoveragePercent,
      invokedBranches = coverage.invokedBranchesCount,
      branches = coverage.branchCount,
      htmlReport = htmlReport
    )
}
