package ba.sake.deder.stryker

import java.util.concurrent.atomic.AtomicReference
import scala.jdk.CollectionConverters.*
import ba.sake.tupson.JsonRW
import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.{ModuleType, ScalaTestModule}
import ba.sake.deder.plugins.Stryker4s

/** A module that can be mutated, with what is needed to compile it again. */
final case class MutableModule(
    id: String,
    scalaVersion: String,
    sources: Seq[os.Path],
    classesDir: os.Path,
    compileClasspath: Seq[os.Path],
    scalacOptions: Seq[String],
    scalacPlugins: Seq[os.Path]
) derives JsonRW

private[stryker] object StrykerTasks {

  private val Category = "Mutation testing"

  /** The Scala version this plugin, and so [[StrykerWorker]], is compiled with: the worker's classpath needs its
    * library. Keep it equal to `scalaVersion` in the root deder.pkl (a test checks it).
    */
  val pluginScalaVersion = "3.9.0"

  def all(config: Stryker4s.Stryker4sPluginConfig, core: CoreTasks): Seq[PluginTask[?]] = {
    val modules = modulesTask(config, core)
    Seq(modules, strykerTask(config, modules, core))
  }

  /** On a Scala module: itself. On a test module: the modules it depends on. */
  private def modulesTask(
      config: Stryker4s.Stryker4sPluginConfig,
      core: CoreTasks
  ): PluginTask[Seq[MutableModule]] =
    TaskBuilder[Seq[MutableModule]]("strykerModules")
      .withDescription("Compile and list the modules that stryker can mutate")
      .withCategory(Category)
      .withSupportedModuleTypes(Set(ModuleType.SCALA, ModuleType.SCALA_TEST))
      .withTransitive(true)
      .dependsOn(core.sourceFiles)
      .dependsOn(core.compile)
      .dependsOn(core.compileClasspath)
      .dependsOn(core.scalaVersion)
      .dependsOn(core.scalacOptions)
      .dependsOn(core.scalacPlugins)
      .build { ctx =>
        val (sources, classesDir, compileClasspath, scalaVersion, scalacOptions, scalacPlugins) = ctx.depResults
        val isTestModule = ctx.module.`type` == ModuleType.SCALA_TEST
        val own = Option.when(!isTestModule && StrykerSettings.forModule(ctx.module.id, config).enabled)(
          MutableModule(
            ctx.module.id,
            scalaVersion,
            sources,
            classesDir,
            compileClasspath,
            scalacOptions,
            scalacPlugins
          )
        )
        (own.toSeq ++ ctx.transitiveResults.flatten.flatten).distinctBy(_.id)
      }

  private def strykerTask(
      config: Stryker4s.Stryker4sPluginConfig,
      modules: PluginTask[Seq[MutableModule]],
      core: CoreTasks
  ): PluginTask[String] =
    TaskBuilder[String]("stryker")
      .withDescription("Test the tests: mutate the code they cover, and report the mutants they don't notice")
      .withCategory(Category)
      .withSupportedModuleTypes(Set(ModuleType.SCALA_TEST))
      // It uses many test JVMs, so not for many modules at once
      .withSingleton(true)
      .dependsOn(modules)
      .dependsOn(core.testClasses)
      .dependsOn(core.runClasspath)
      .dependsOn(core.scalaVersion)
      .dependsOn(core.javaHome)
      .build { ctx =>
        val (available, tests, runClasspath, testScalaVersion, javaHome) = ctx.depResults
        val moduleId = ctx.module.id
        val testModule = ctx.module.asInstanceOf[ScalaTestModule]
        val settings = StrykerSettings.forModule(moduleId, config)
        if !settings.enabled then throw RuntimeException(s"Stryker4s is disabled for module $moduleId")
        if tests.isEmpty then throw RuntimeException(s"Module $moduleId has no tests")
        val directDeps = testModule.moduleDeps.asScala.toSeq.map(_.id)
        val mutated = selectModules(moduleId, testScalaVersion, available, directDeps, settings.mutateModules)

        def fetch(dependencies: Seq[String]): Seq[os.Path] =
          ctx.fetchDependencies(dependencies.map(Dependency(_, pluginScalaVersion)))
        val testRunner = fetch(Seq(testRunnerDependency(settings.stryker4sVersion, testScalaVersion)))
        checkScalaVersions(mutated, testRunner.map(_.last))
        val job = StrykerJob(
          projectRoot = ctx.projectRoot.toString,
          outputDir = ctx.out.toString,
          modules = mutated.map { m =>
            JobModule(
              id = m.id,
              scalaVersion = m.scalaVersion,
              sources = m.sources.map(_.toString),
              classesDir = m.classesDir.toString,
              // The normal classes too: they have the classes of generated and Java sources
              classpath = (m.compileClasspath :+ m.classesDir).distinct.map(_.toString),
              scalacOptions =
                ScalaCompilers.optionsForMutatedCode(m.scalacOptions) ++ m.scalacPlugins.map(p => s"-Xplugin:$p"),
              compiler = fetch(Seq(ScalaCompilers.dependency(m.scalaVersion))).map(_.toString)
            )
          },
          testClasspath = runClasspath.map(_.toString),
          testRunner = testRunner.map(_.toString),
          testFrameworks = testModule.testFrameworks.asScala.toSeq,
          testSuites = tests.suiteNames,
          // Like Deder's test task
          javaHome = javaHome.map(_.toString).orElse(sys.env.get("JAVA_HOME").filter(_.nonEmpty)),
          jvmOptions = testModule.jvmOptions.asScala.toSeq
        )
        val dialect = ScalaCompilers.dialect(testScalaVersion, mutated.flatMap(_.scalacOptions))
        os.makeDir.all(ctx.out)
        val jobFile = ctx.out / "job.conf"
        os.write.over(jobFile, StrykerJob.render(job, StrykerJob.stryker4sConfig(settings, moduleId, dialect)))

        val command = Seq(
          (os.Path(sys.props("java.home")) / "bin" / "java").toString,
          // for the Scala compiler
          "-Xss8m",
          "-cp",
          (workerLocation +: fetch(workerDependencies(settings.stryker4sVersion))).mkString(java.io.File.pathSeparator),
          "ba.sake.deder.stryker.StrykerWorker",
          jobFile.toString
        ) ++ ctx.args
        ctx.log.debug(command.mkString(" "))
        // The test JVMs inherit the worker's environment
        runWorker(command, ctx.projectRoot, testModule.forkEnv.asScala.toMap, ctx.log)
      }

  /** Runs the worker, forwards its log and returns its result. */
  private def runWorker(command: Seq[String], cwd: os.Path, env: Map[String, String], log: Logger): String = {
    val result = AtomicReference("")
    val worker = os
      .proc(command)
      .spawn(
        cwd = cwd,
        env = env,
        stdin = os.Pipe,
        stdout = os.ProcessOutput.Readlines { line =>
          WorkerOutput.parse(line) match {
            case (WorkerOutput.Result, text) => result.set(text)
            case (WorkerOutput.Error, text)  => log.error(text)
            case (WorkerOutput.Warn, text)   => log.warn(text)
            case (WorkerOutput.Info, text)   => log.info(text)
            case (_, text)                   => log.debug(text)
          }
        },
        mergeErrIntoOut = true
      )
    try worker.join()
    finally
      // Cancelled: the worker stops its test JVMs when it is terminated, so it gets some time
      if worker.isAlive() then worker.destroy(shutdownGracePeriod = 10000)
    worker.exitCode() match {
      case 0                               => result.get
      case WorkerOutput.BelowBreakExitCode => throw RuntimeException(result.get)
      case code =>
        val reason = if result.get.isEmpty then s"exit code $code" else result.get
        throw RuntimeException(s"Stryker4s failed: $reason")
    }
  }

  /** The modules to mutate: the configured ones, or the direct dependencies of the test module. */
  def selectModules(
      testModuleId: String,
      testScalaVersion: String,
      available: Seq[MutableModule],
      directDeps: Seq[String],
      configured: Seq[String]
  ): Seq[MutableModule] = {
    val unknown = configured.filterNot(id => available.exists(_.id == id))
    if unknown.nonEmpty then
      throw RuntimeException(
        s"Cannot mutate ${unknown.mkString(", ")}: not an enabled Scala module that $testModuleId depends on. " +
          s"Available: ${available.map(_.id).mkString(", ")}"
      )
    val ids = if configured.isEmpty then directDeps else configured
    val selected = available.filter(m => ids.contains(m.id))
    if selected.isEmpty then
      throw RuntimeException(
        s"Nothing to mutate: $testModuleId has no enabled Scala module in its moduleDeps. " +
          "Set mutateModules to mutate modules it depends on indirectly"
      )
    // The mutated code and the test JVM use the same Stryker4s test runner, which is built per Scala binary version
    val testBinaryVersion = ScalaCompilers.binaryVersion(testScalaVersion)
    selected.find(m => ScalaCompilers.binaryVersion(m.scalaVersion) != testBinaryVersion).foreach { m =>
      throw RuntimeException(
        s"Cannot mutate ${m.id}: it uses Scala ${m.scalaVersion}, but $testModuleId uses Scala $testScalaVersion"
      )
    }
    selected
  }

  /** Mutated code is compiled with Stryker4s' test runner on the classpath. A Scala 3 compiler can read only libraries
    * built with its own or an older minor version, so the module's must not be older than the test runner's.
    */
  def checkScalaVersions(modules: Seq[MutableModule], testRunnerJars: Seq[String]): Unit = {
    def minor(version: String) = version.split('.')(1).toInt
    testRunnerJars.collectFirst { case Scala3Library(version) => version }.foreach { runnerVersion =>
      modules.filter(m => ScalaCompilers.isScala3(m.scalaVersion)).find(m => minor(m.scalaVersion) < minor(runnerVersion))
        .foreach { m =>
          throw RuntimeException(
            s"Cannot mutate ${m.id}: it uses Scala ${m.scalaVersion}, but this Stryker4s version needs Scala " +
              s"3.${minor(runnerVersion)} or newer for Scala 3 modules"
          )
        }
    }
  }

  private val Scala3Library = """scala3-library_3-(3\.\d+\.\d+.*)\.jar""".r

  def testRunnerDependency(stryker4sVersion: String, scalaVersion: String): String =
    s"io.stryker-mutator:stryker4s-testrunner_${ScalaCompilers.binaryVersion(scalaVersion)}:$stryker4sVersion"

  /** Stryker4s, what the worker uses besides it, and the Scala library the plugin is compiled with. */
  def workerDependencies(stryker4sVersion: String): Seq[String] =
    Seq(
      s"io.stryker-mutator:stryker4s-core_3:$stryker4sVersion",
      "org.scala-sbt:test-interface:1.0",
      s"org.scala-lang:scala3-interfaces:$pluginScalaVersion",
      s"org.scala-lang:scala-library:$pluginScalaVersion",
      s"org.scala-lang:scala3-library_3:$pluginScalaVersion"
    )

  /** The JAR (or classes directory) with [[StrykerWorker]]: this plugin's own. */
  private def workerLocation: os.Path =
    os.Path(java.nio.file.Paths.get(StrykerWorker.getClass.getProtectionDomain.getCodeSource.getLocation.toURI))
}
