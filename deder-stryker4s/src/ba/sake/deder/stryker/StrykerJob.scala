package ba.sake.deder.stryker

import com.typesafe.config.{Config, ConfigFactory, ConfigRenderOptions, ConfigValueFactory}
import scala.jdk.CollectionConverters.*

/** A module to mutate, as the worker needs it.
  *
  * @param classesDir
  *   its normal classes, which the mutated ones shadow
  * @param mutatedClassesDir
  *   where the plugin compiles its mutated sources
  */
private[stryker] final case class JobModule(
    sources: Seq[String],
    classesDir: String,
    mutatedClassesDir: String
)

/** A test framework with its test classes. */
private[stryker] final case class JobFramework(className: String, suites: Seq[JobSuite])

private[stryker] final case class JobSuite(className: String, fingerprint: JobFingerprint)

/** What makes a class a test class, see `sbt.testing.Fingerprint`. */
private[stryker] enum JobFingerprint {
  case Subclass(superclass: String, isModule: Boolean, requireNoArgConstructor: Boolean)
  case Annotated(annotation: String, isModule: Boolean)
}

/** What [[StrykerWorker]] runs, passed in a file. The paths are absolute.
  *
  * @param mutatedDir
  *   for mutated sources
  * @param testClasspath
  *   the test module's normal runtime classpath
  * @param testRunner
  *   classpath of Stryker4s' test runner, which runs in the test JVMs
  */
private[stryker] final case class StrykerJob(
    projectRoot: String,
    mutatedDir: String,
    reportDir: String,
    modules: Seq[JobModule],
    testClasspath: Seq[String],
    testRunner: Seq[String],
    testFrameworks: Seq[JobFramework],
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
        "sources" -> m.sources,
        "classes-dir" -> m.classesDir,
        "mutated-classes-dir" -> m.mutatedClassesDir
      )
    }
    val frameworks = job.testFrameworks.map { f =>
      val suites = f.suites.map(s => Map("class-name" -> s.className) ++ renderFingerprint(s.fingerprint))
      Map("class-name" -> f.className, "suites" -> suites)
    }
    val jobValues = Map(
      "project-root" -> job.projectRoot,
      "mutated-dir" -> job.mutatedDir,
      "report-dir" -> job.reportDir,
      "modules" -> modules,
      "test-classpath" -> job.testClasspath,
      "test-runner" -> job.testRunner,
      "test-frameworks" -> frameworks,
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
      mutatedDir = job.getString("mutated-dir"),
      reportDir = job.getString("report-dir"),
      modules = job.getConfigList("modules").asScala.toSeq.map { m =>
        JobModule(
          sources = strings(m, "sources"),
          classesDir = m.getString("classes-dir"),
          mutatedClassesDir = m.getString("mutated-classes-dir")
        )
      },
      testClasspath = strings(job, "test-classpath"),
      testRunner = strings(job, "test-runner"),
      testFrameworks = job.getConfigList("test-frameworks").asScala.toSeq.map { f =>
        val suites = f.getConfigList("suites").asScala.toSeq
        JobFramework(f.getString("class-name"), suites.map(s => JobSuite(s.getString("class-name"), readFingerprint(s))))
      },
      javaHome = Option.when(job.hasPath("java-home"))(job.getString("java-home")),
      jvmOptions = strings(job, "jvm-options")
    )
  }

  private def renderFingerprint(fingerprint: JobFingerprint): Map[String, Any] = fingerprint match {
    case JobFingerprint.Subclass(superclass, isModule, requireNoArgConstructor) =>
      Map("superclass" -> superclass, "is-module" -> isModule, "no-arg-constructor" -> requireNoArgConstructor)
    case JobFingerprint.Annotated(annotation, isModule) =>
      Map("annotation" -> annotation, "is-module" -> isModule)
  }

  private def readFingerprint(suite: Config): JobFingerprint = {
    val isModule = suite.getBoolean("is-module")
    if suite.hasPath("annotation") then JobFingerprint.Annotated(suite.getString("annotation"), isModule)
    else JobFingerprint.Subclass(suite.getString("superclass"), isModule, suite.getBoolean("no-arg-constructor"))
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
