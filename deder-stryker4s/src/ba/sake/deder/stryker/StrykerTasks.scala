package ba.sake.deder.stryker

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
    val pluginConfig = configTask(config)
    val modules = modulesTask(config, pluginConfig, core)
    Seq(pluginConfig, modules, strykerTask(config, pluginConfig, modules, core))
  }

  /** The other tasks depend on this task, so they run again in watch mode when the config changes. A hash, because the
    * config can hold secrets and task results are printed and stored on disk.
    */
  private def configTask(config: Stryker4s.Stryker4sPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("strykerConfig")
      .withDescription("Hash of the stryker4s plugin config of the module")
      .withCategory(Category)
      .withSupportedModuleTypes(Set(ModuleType.SCALA, ModuleType.SCALA_TEST))
      .build(ctx => summon[Hashable[String]].hash(StrykerSettings.forModule(ctx.module.id, config).toString))

  /** On a Scala module: itself. On a test module: the modules it depends on. */
  private def modulesTask(
      config: Stryker4s.Stryker4sPluginConfig,
      configTask: TaskRef[String],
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
      .dependsOn(configTask)
      .build { ctx =>
        val (sources, compiled, compileClasspath, scalaVersion, scalacOptions, scalacPlugins, _) = ctx.depResults
        val isTestModule = ctx.module.`type` == ModuleType.SCALA_TEST
        val own = Option.when(!isTestModule && StrykerSettings.forModule(ctx.module.id, config).enabled)(
          MutableModule(
            ctx.module.id,
            scalaVersion,
            sources,
            compiled.classesDir,
            compileClasspath,
            scalacOptions,
            scalacPlugins
          )
        )
        (own.toSeq ++ ctx.transitiveResults.flatten.flatten).distinctBy(_.id)
      }

  private def strykerTask(
      config: Stryker4s.Stryker4sPluginConfig,
      configTask: TaskRef[String],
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
      .dependsOn(configTask)
      .build { ctx =>
        val (available, tests, runClasspath, testScalaVersion, javaHome, _) = ctx.depResults
        val moduleId = ctx.module.id
        val testModule = ctx.module.asInstanceOf[ScalaTestModule]
        val settings = StrykerSettings.forModule(moduleId, config)
        if !settings.enabled then throw RuntimeException(s"Stryker4s is disabled for module $moduleId")
        if tests.isEmpty then throw RuntimeException(s"Module $moduleId has no tests")
        val directDeps = testModule.moduleDeps.asScala.toSeq.map(_.id)
        val mutated = selectModules(moduleId, testScalaVersion, available, directDeps, settings.mutateModules)

        def fetch(dependencies: Seq[String]): Seq[os.Path] =
          ctx.fetchDependencies(FetchRequest(dependencies.map(Dependency(_, pluginScalaVersion))))
        val testRunner = fetch(Seq(testRunnerDependency(settings.stryker4sVersion, testScalaVersion)))
        checkScalaVersions(mutated, testRunner.map(_.last))
        val mutatedDir = ctx.out / "mutated"
        val job = StrykerJob(
          projectRoot = ctx.projectRoot.toString,
          mutatedDir = mutatedDir.toString,
          reportDir = (ctx.out / "report").toString,
          modules = mutated.map { m =>
            JobModule(m.sources.map(_.toString), m.classesDir.toString, mutatedClassesDir(ctx.out, m.id).toString)
          },
          testClasspath = runClasspath.map(_.toString),
          testRunner = testRunner.map(_.toString),
          testFrameworks = jobFrameworks(tests.frameworks),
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
          "-cp",
          (workerLocation +: fetch(workerDependencies(settings.stryker4sVersion))).mkString(java.io.File.pathSeparator),
          "ba.sake.deder.stryker.StrykerWorker",
          jobFile.toString
        ) ++ ctx.args
        ctx.log.debug(command.mkString(" "))
        // The test JVMs inherit the worker's environment
        WorkerProcess.run(command, ctx.projectRoot, testModule.forkEnv.asScala.toMap, ctx.log) { () =>
          compileMutated(ctx, mutated, testRunner, mutatedDir)
        }
      }

  /** Compiles the modules like the `compile` task, but with the mutated sources that Stryker4s wrote to `mutatedDir`.
    * Only Scala sources: the normal classes, on the classpath, have the Java and generated ones.
    */
  private def compileMutated(
      ctx: TaskContext[?],
      modules: Seq[MutableModule],
      testRunner: Seq[os.Path],
      mutatedDir: os.Path
  ): Seq[CompileError] =
    modules.flatMap { m =>
      val request = CompileRequest(
        scalaVersion = m.scalaVersion,
        sources = mutatedSources(m.sources.filter(_.ext == "scala"), ctx.projectRoot, mutatedDir),
        // mutated code reads the mutation switch in the test runner
        classpath = (m.compileClasspath ++ Seq(m.classesDir) ++ testRunner).distinct,
        classesDir = mutatedClassesDir(ctx.out, m.id)
      ).withScalacOptions(ScalaCompilers.optionsForMutatedCode(m.scalacOptions)).withScalacPlugins(m.scalacPlugins)
      ctx.compile(request).errors.map(e => CompileError(e.message, e.file.map(_.toString), e.line, e.offset))
    }

  /** The sources, with the mutated copy of those that have one. */
  def mutatedSources(sources: Seq[os.Path], projectRoot: os.Path, mutatedDir: os.Path): Seq[os.Path] =
    sources.map { source =>
      val mutated = mutatedDir / source.relativeTo(projectRoot)
      if os.exists(mutated) then mutated else source
    }

  private def mutatedClassesDir(out: os.Path, moduleId: String): os.Path = out / "classes" / moduleId

  def jobFrameworks(tests: Seq[DiscoveredFramework]): Seq[JobFramework] =
    tests.filter(_.suites.nonEmpty).map { framework =>
      val suites = framework.suites.map { suite =>
        val fingerprint = suite.fingerprint match {
          case f: TestFingerprint.Subclass =>
            JobFingerprint.Subclass(f.superclassName, f.isModule, f.requireNoArgConstructor)
          case f: TestFingerprint.Annotated => JobFingerprint.Annotated(f.annotationName, f.isModule)
        }
        JobSuite(suite.className, fingerprint)
      }
      JobFramework(framework.className, suites)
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

  /** Stryker4s, and the Scala library the plugin is compiled with. */
  def workerDependencies(stryker4sVersion: String): Seq[String] =
    Seq(
      s"io.stryker-mutator:stryker4s-core_3:$stryker4sVersion",
      s"org.scala-lang:scala-library:$pluginScalaVersion",
      s"org.scala-lang:scala3-library_3:$pluginScalaVersion"
    )

  /** The JAR (or classes directory) with [[StrykerWorker]]: this plugin's own. */
  private def workerLocation: os.Path =
    os.Path(java.nio.file.Paths.get(StrykerWorker.getClass.getProtectionDomain.getCodeSource.getLocation.toURI))
}
