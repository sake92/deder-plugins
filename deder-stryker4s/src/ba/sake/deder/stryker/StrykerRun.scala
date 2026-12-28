package ba.sake.deder.stryker

import cats.data.NonEmptyList
import cats.effect.{Deferred, IO, Resource}
import cats.syntax.all.*
import fs2.Stream
import fs2.io.file.{Files, Path}
import java.io.{BufferedReader, File, InputStreamReader}
import java.nio.charset.StandardCharsets.UTF_8
import mutationtesting.MetricsResult
import scala.concurrent.duration.FiniteDuration
import stryker4s.Stryker4s
import stryker4s.config.*
import stryker4s.config.source.{CliConfigSource, FileConfigSource}
import stryker4s.extension.FileExtensions.*
import stryker4s.files.{DesktopFileIO, DiskFileIO, FileResolver, Glob}
import stryker4s.log.Logger
import stryker4s.model.{CompilerErrMsg, MutantResultsPerFile, MutatedFile, RunResult, TestRunnerId}
import stryker4s.mutants.findmutants.{MutantFinder, MutantMatcherImpl}
import stryker4s.mutants.tree.{InstrumenterOptions, MutantCollector, MutantInstrumenter}
import stryker4s.mutants.{Mutator, TreeTraverserImpl}
import stryker4s.report.*
import stryker4s.report.dashboard.DashboardConfigProvider
import stryker4s.run.testrunner.ProcessTestRunner
import stryker4s.run.threshold.{ScoreStatus, SuccessStatus}
import stryker4s.run.{MutantRunner, ResourcePool, RollbackHandler, TestRunner}
import stryker4s.testrunner.api
import sttp.client4.Backend
import sttp.client4.httpclient.fs2.HttpClientFs2Backend

/** One run of Stryker4s, put together from its parts like in `stryker4s.run.Stryker4sRunner`. That one writes into a
  * `target` directory and searches the whole project for sources: here everything goes to the job's directories,
  * and the sources come from Deder.
  */
private[stryker] class StrykerRun(
    job: StrykerJob,
    jobFile: File,
    args: List[String],
    timeout: Deferred[IO, FiniteDuration]
)(using log: Logger) {

  private val mutatedDir = Path(job.mutatedDir)
  private val reportDir = Path(job.reportDir)

  def run: IO[ScoreStatus] = loadConfig.flatMap { config =>
    given Config = config
    config.showHelpMessage match {
      case Some(help) => IO(log.info(help)).as(SuccessStatus)
      case None       => Files[IO].deleteRecursively(reportDir).voidError *> stryker4s.run()
    }
  }

  /** Stryker4s takes the first source that has a value: the arguments, `stryker4s.conf` in the working directory (the
    * project root), the job file.
    */
  private def loadConfig: IO[Config] =
    for {
      jobSource <- FileConfigSource.load[IO](Path(jobFile.getPath))
      config <- ConfigLoader.loadAll[IO](List(jobSource, CliConfigSource[IO](args)))
    } yield {
      // Only exclusions: from all sources
      val mutate = if config.mutate.forall(_.startsWith("!")) then "**.scala" +: config.mutate else config.mutate
      config.copy(baseDir = Path(job.projectRoot), mutate = mutate)
    }

  private def stryker4s(using config: Config): Stryker4s = {
    val instrumenter = MutantInstrumenter(InstrumenterOptions.testRunner)
    val reporter = new AggregateReporter(reporters) {
      override def onRunFinished(event: FinishedRunEvent): IO[Unit] =
        super.onRunFinished(event.copy(reportsLocation = reportDir))
    }
    // Sources that are not mutated are compiled from their original place
    val noFiles = new FileResolver { def files: Stream[IO, Path] = Stream.empty }
    val runner =
      new MutantRunner(dir => testRunners(dir).map(ResourcePool(_)), noFiles, RollbackHandler(instrumenter), reporter) {
        override def prepareEnv(mutatedFiles: Seq[MutatedFile]): Resource[IO, Path] = {
          val prepare = Files[IO].deleteRecursively(mutatedDir).voidError *>
            Files[IO].createDirectories(mutatedDir) *>
            Stream.emits(mutatedFiles).through(writeMutatedFile(mutatedDir)).compile.drain
          // kept afterwards, for troubleshooting
          prepare.as(mutatedDir).toResource
        }
      }
    val mutator = Mutator(MutantFinder(), MutantCollector(TreeTraverserImpl(), MutantMatcherImpl()), instrumenter)
    new Stryker4s(sourcesToMutate, mutator, runner, reporter) {
      override def createAndReportResults(results: RunResult, ignored: MutantResultsPerFile): IO[MetricsResult] =
        super.createAndReportResults(results, ignored).flatTap { metrics =>
          IO.println(WorkerOutput.format(WorkerOutput.Result, StrykerRun.summary(metrics, config)))
        }
    }
  }

  private def sourcesToMutate(using config: Config): FileResolver = {
    val matcher = Glob.matcher(config.baseDir, config.mutate)
    val sources = job.modules.flatMap(_.sources).distinct.filter(_.endsWith(".scala")).map(Path(_))
    new FileResolver { def files: Stream[IO, Path] = Stream.emits(sources.filter(matcher.matches)) }
  }

  private def reporters(using Config): List[Reporter] = {
    given Resource[IO, Backend[IO]] = HttpClientFs2Backend.resource[IO]()
    summon[Config].reporters.toList.map {
      case Console   => ConsoleReporter()
      case Html      => HtmlReporter(DiskFileIO(), DesktopFileIO())
      case Json      => JsonReporter(DiskFileIO())
      case Dashboard => DashboardReporter(DashboardConfigProvider[IO]())
    }
  }

  private val allTestGroups = job.testFrameworks.map { framework =>
    val tasks = framework.suites.map { suite =>
      val fingerprint: api.Fingerprint = suite.fingerprint match {
        case JobFingerprint.Subclass(superclass, isModule, requireNoArgConstructor) =>
          api.SubclassFingerprint(isModule, superclass, requireNoArgConstructor)
        case JobFingerprint.Annotated(annotation, isModule) => api.AnnotatedFingerprint(isModule, annotation)
      }
      api.TaskDefinition(suite.className, fingerprint, explicitlySpecified = false, Seq(api.SuiteSelector()))
    }
    api.TestGroup(framework.className, tasks)
  }

  /** Asks the plugin to compile the modules with the mutated sources, see [[WorkerProcess]]. */
  private def compileMutated(): Seq[CompileError] = {
    println(WorkerOutput.format(WorkerOutput.Compile, "Compiling mutated sources"))
    val answer = StrykerRun.stdin.readLine()
    if answer == null then throw RuntimeException("Deder stopped before it compiled the mutated sources")
    CompileErrors.parse(answer)
  }

  /** Compiles the modules with the mutated sources in `dir`, and creates (doesn't start) the test JVMs. All mutants are
    * compiled at once, a test JVM switches one on at a time.
    */
  private def testRunners(dir: Path)(using
      config: Config
  ): Either[NonEmptyList[CompilerErrMsg], NonEmptyList[Resource[IO, TestRunner]]] = {
    val errors = compileMutated().map(_.toStryker(dir))
    NonEmptyList.fromList(errors.toList).toLeft {
      val testFilter = TestFilter()
      val testGroups =
        allTestGroups.map(g => g.copy(taskDefs = g.taskDefs.filter(t => testFilter(t.fullyQualifiedName))))
      val classpath = StrykerRun.mutatedClasspath(
        job.testClasspath,
        job.modules.map(m => m.classesDir -> m.mutatedClassesDir).toMap
      ) ++ job.testRunner
      val count = if config.debug.debugTestRunner then 1 else config.concurrency
      log.info(s"Creating $count test-runner(s)")
      NonEmptyList.fromListUnsafe((1 to count).toList).map { id =>
        ProcessTestRunner.create(
          job.javaHome.map(File(_)),
          classpath.map(Path(_)),
          job.jvmOptions,
          testGroups,
          TestRunnerId(id),
          timeout
        )
      }
    }
  }
}

private[stryker] object StrykerRun {

  // one reader for all answers, since it reads ahead
  private lazy val stdin = BufferedReader(InputStreamReader(System.in, UTF_8))

  /** The test classpath with each directory of mutated classes right before the normal one, which it shadows. */
  def mutatedClasspath(testClasspath: Seq[String], mutatedByNormal: Map[String, String]): Seq[String] = {
    val missing = mutatedByNormal.keySet -- testClasspath
    require(missing.isEmpty, s"Not on the test classpath, so it cannot be mutated: ${missing.mkString(", ")}")
    testClasspath.flatMap(entry => mutatedByNormal.get(entry).toSeq :+ entry)
  }

  def summary(metrics: MetricsResult, config: Config): String =
    if metrics.mutationScore.isNaN then "No mutants were tested"
    else {
      val score = String.format(java.util.Locale.ROOT, "%.2f%%", metrics.mutationScore)
      val tested = s"${metrics.totalDetected} of ${metrics.totalValid} mutants detected"
      val belowBreak = metrics.mutationScore < config.thresholds.break
      if belowBreak then s"Mutation score $score is below the minimum ${config.thresholds.break}% ($tested)"
      else s"Mutation score: $score ($tested)"
    }
}
