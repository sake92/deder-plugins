package ba.sake.deder.jacoco

import java.io.FileOutputStream
import scala.util.Using
import org.jacoco.core.analysis.{Analyzer, CoverageBuilder, ICounter, IBundleCoverage}
import org.jacoco.core.tools.ExecFileLoader
import org.jacoco.report.{
  DirectorySourceFileLocator,
  FileMultiReportOutput,
  IReportVisitor,
  MultiSourceFileLocator
}
import org.jacoco.report.csv.CSVFormatter
import org.jacoco.report.html.HTMLFormatter
import org.jacoco.report.xml.XMLFormatter

/** One coverage counter, in percent. A counter with nothing to cover counts as fully covered. */
final case class Coverage(covered: Int, total: Int) {
  def percent: Double = if total == 0 then 100.0 else covered * 100.0 / total
  def format: String = f"$percent%.2f%% ($covered/$total)"
}

object Coverage {
  def of(counter: ICounter): Coverage = Coverage(counter.getCoveredCount, counter.getTotalCount)
}

final case class CoverageSummary(line: Coverage, branch: Coverage, instruction: Coverage, htmlReport: os.Path) {

  def format(projectRoot: os.Path): String =
    s"Line coverage: ${line.format}, branch coverage: ${branch.format}, instruction coverage: ${instruction.format}. " +
      s"Report: ${htmlReport.relativeTo(projectRoot)}"

  /** Why the coverage is too low, if it is. A minimum of 0 is never failed. */
  def belowMinimum(minimumLine: Double, minimumBranch: Double, minimumInstruction: Double): Seq[String] =
    Seq(("Line", line, minimumLine), ("Branch", branch, minimumBranch), ("Instruction", instruction, minimumInstruction))
      .collect {
        case (name, coverage, minimum) if coverage.percent < minimum =>
          f"$name coverage ${coverage.percent}%.2f%% is below the minimum $minimum%.2f%%"
      }
}

object JacocoReport {

  /** Whether the class (fully qualified, with dots) is reported, given `includes` and `excludes` patterns where `*`
    * matches any characters and `?` one character. Empty `includes` means all classes.
    */
  def isIncluded(className: String, includes: Seq[String], excludes: Seq[String]): Boolean = {
    def matches(patterns: Seq[String]) = patterns.exists(p => className.matches(toRegex(p)))
    (includes.isEmpty || matches(includes)) && !matches(excludes)
  }

  private def toRegex(pattern: String): String =
    pattern.map {
      case '*' => ".*"
      case '?' => "."
      case c   => java.util.regex.Pattern.quote(c.toString)
    }.mkString

  /** Class files of the module that are reported. */
  private[jacoco] def classFiles(module: CoveredModule): Seq[os.Path] =
    if !os.exists(module.classesDir) then Seq.empty
    else
      os.walk(module.classesDir).filter { file =>
        file.ext == "class" && {
          val className = file.relativeTo(module.classesDir).segments.mkString(".").stripSuffix(".class")
          isIncluded(className, module.includes, module.excludes)
        }
      }

  /** Reads the execution data and writes `html`, `xml` and `csv` reports into `outDir`. */
  def write(title: String, modules: Seq[CoveredModule], execFile: os.Path, outDir: os.Path): CoverageSummary = {
    val loader = ExecFileLoader()
    loader.load(execFile.toIO)
    val bundle = analyze(title, modules, loader)
    val sources = MultiSourceFileLocator(4)
    modules.flatMap(_.sourceDirs).distinct.filter(os.exists(_)).foreach { dir =>
      sources.add(DirectorySourceFileLocator(dir.toIO, "UTF-8", 4))
    }
    val html = outDir / "html"
    val xml = outDir / "xml"
    val csv = outDir / "csv"
    Seq(html, xml, csv).foreach { dir =>
      os.remove.all(dir)
      os.makeDir.all(dir)
    }
    def report(visitor: IReportVisitor): Unit = {
      visitor.visitInfo(loader.getSessionInfoStore.getInfos, loader.getExecutionDataStore.getContents)
      visitor.visitBundle(bundle, sources)
      visitor.visitEnd()
    }
    report(HTMLFormatter().createVisitor(FileMultiReportOutput(html.toIO)))
    Using.resource(FileOutputStream((xml / "jacoco.xml").toIO))(out => report(XMLFormatter().createVisitor(out)))
    Using.resource(FileOutputStream((csv / "jacoco.csv").toIO))(out => report(CSVFormatter().createVisitor(out)))
    summary(bundle, html / "index.html")
  }

  private def analyze(title: String, modules: Seq[CoveredModule], loader: ExecFileLoader): IBundleCoverage = {
    val builder = CoverageBuilder()
    val analyzer = Analyzer(loader.getExecutionDataStore, builder)
    val files = for module <- modules; file <- classFiles(module) yield (module, file)
    duplicateClasses(files).headOption.foreach { (className, moduleIds) =>
      throw RuntimeException(
        s"Modules ${moduleIds.mkString(" and ")} have different classes with the same name, $className. JaCoCo can't " +
          "report both: rename one, or exclude it with excludes in the jacoco config of its module"
      )
    }
    files.foreach((_, file) => analyzer.analyzeAll(file.toIO))
    builder.getBundle(title)
  }

  /** Classes that are in several modules with different contents, with the ids of the modules. JaCoCo fails on them,
    * without saying where the other class is.
    */
  private[jacoco] def duplicateClasses(files: Seq[(CoveredModule, os.Path)]): Seq[(String, Seq[String])] =
    files
      .groupBy((module, file) => file.relativeTo(module.classesDir).segments.mkString(".").stripSuffix(".class"))
      .toSeq
      .collect {
        // module-info and package-info have no code, so JaCoCo skips them
        case (className, same)
            if same.sizeIs > 1 && !className.endsWith("-info") &&
              same.map((_, file) => os.read.bytes(file).toSeq).distinct.sizeIs > 1 =>
          className -> same.map((module, _) => module.moduleId)
      }
      .sortBy(_._1)

  private[jacoco] def summary(bundle: IBundleCoverage, htmlReport: os.Path): CoverageSummary =
    CoverageSummary(
      line = Coverage.of(bundle.getLineCounter),
      branch = Coverage.of(bundle.getBranchCounter),
      instruction = Coverage.of(bundle.getInstructionCounter),
      htmlReport = htmlReport
    )
}
