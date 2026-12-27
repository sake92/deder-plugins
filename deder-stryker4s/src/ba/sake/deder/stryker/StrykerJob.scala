package ba.sake.deder.stryker

import com.typesafe.config.{Config, ConfigFactory, ConfigRenderOptions, ConfigValueFactory}
import scala.jdk.CollectionConverters.*

/** A module to mutate, as the worker needs it.
  *
  * @param classesDir
  *   its normal classes, which the mutated ones shadow
  * @param compiler
  *   classpath of its Scala compiler
  */
private[stryker] final case class JobModule(
    id: String,
    scalaVersion: String,
    sources: Seq[String],
    classesDir: String,
    classpath: Seq[String],
    scalacOptions: Seq[String],
    compiler: Seq[String]
)

/** What [[StrykerWorker]] runs, passed in a file. The paths are absolute.
  *
  * @param outputDir
  *   for mutated sources, their classes and the report
  * @param testClasspath
  *   the test module's normal runtime classpath
  * @param testRunner
  *   classpath of Stryker4s' test runner, which runs in the test JVMs
  */
private[stryker] final case class StrykerJob(
    projectRoot: String,
    outputDir: String,
    modules: Seq[JobModule],
    testClasspath: Seq[String],
    testRunner: Seq[String],
    testFrameworks: Seq[String],
    testSuites: Seq[String],
    javaHome: Option[String],
    jvmOptions: Seq[String]
)

/** The job file: HOCON, with the job in `job` and Stryker4s' settings in `stryker4s`, like in `stryker4s.conf`, so
  * Stryker4s reads those itself.
  *
  * The worker uses this too, so only the JDK, the Scala library and Stryker4s' dependencies are available here.
  */
private[stryker] object StrykerJob {

  def render(job: StrykerJob, stryker4s: Map[String, Any]): String = {
    val modules = job.modules.map { m =>
      Map(
        "id" -> m.id,
        "scala-version" -> m.scalaVersion,
        "sources" -> m.sources,
        "classes-dir" -> m.classesDir,
        "classpath" -> m.classpath,
        "scalac-options" -> m.scalacOptions,
        "compiler" -> m.compiler
      )
    }
    val jobValues = Map(
      "project-root" -> job.projectRoot,
      "output-dir" -> job.outputDir,
      "modules" -> modules,
      "test-classpath" -> job.testClasspath,
      "test-runner" -> job.testRunner,
      "test-frameworks" -> job.testFrameworks,
      "test-suites" -> job.testSuites,
      "jvm-options" -> job.jvmOptions
    ) ++ job.javaHome.map("java-home" -> _)
    ConfigValueFactory
      .fromAnyRef(toJava(Map("job" -> jobValues, "stryker4s" -> stryker4s)))
      .render(ConfigRenderOptions.concise().setFormatted(true))
  }

  def read(file: java.io.File): StrykerJob = {
    val job = ConfigFactory.parseFile(file).getConfig("job")
    def strings(config: Config, key: String) = config.getStringList(key).asScala.toSeq
    StrykerJob(
      projectRoot = job.getString("project-root"),
      outputDir = job.getString("output-dir"),
      modules = job.getConfigList("modules").asScala.toSeq.map { m =>
        JobModule(
          id = m.getString("id"),
          scalaVersion = m.getString("scala-version"),
          sources = strings(m, "sources"),
          classesDir = m.getString("classes-dir"),
          classpath = strings(m, "classpath"),
          scalacOptions = strings(m, "scalac-options"),
          compiler = strings(m, "compiler")
        )
      },
      testClasspath = strings(job, "test-classpath"),
      testRunner = strings(job, "test-runner"),
      testFrameworks = strings(job, "test-frameworks"),
      testSuites = strings(job, "test-suites"),
      javaHome = Option.when(job.hasPath("java-home"))(job.getString("java-home")),
      jvmOptions = strings(job, "jvm-options")
    )
  }

  /** The settings in the format of `stryker4s.conf`. */
  def stryker4sConfig(settings: StrykerSettings, moduleId: String, dialect: String): Map[String, Any] =
    Map(
      "mutate" -> (if settings.mutate.isEmpty then Seq("**.scala") else settings.mutate),
      "test-filter" -> settings.testFilter,
      "reporters" -> settings.reporters,
      "excluded-mutations" -> settings.excludedMutations,
      "thresholds" -> Map(
        "high" -> settings.thresholdHigh,
        "low" -> settings.thresholdLow,
        "break" -> settings.thresholdBreak
      ),
      "timeout" -> settings.timeoutMillis,
      "timeout-factor" -> settings.timeoutFactor,
      "scala-dialect" -> dialect,
      "dashboard" -> Map("module" -> moduleId)
    ) ++ settings.concurrency.map("concurrency" -> _)

  private def toJava(value: Any): Any = value match {
    case map: Map[?, ?] => map.map((k, v) => k.toString -> toJava(v)).asJava
    case seq: Seq[?]    => seq.map(toJava).asJava
    case other          => other
  }
}
