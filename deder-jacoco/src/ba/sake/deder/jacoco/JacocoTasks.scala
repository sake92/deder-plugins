package ba.sake.deder.jacoco

import ba.sake.tupson.JsonRW
import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.plugins.Jacoco

/** A module whose classes are reported: its normal classes directory, its sources and which classes to include. */
final case class CoveredModule(
    moduleId: String,
    classesDir: os.Path,
    sourceDirs: Seq[os.Path],
    includes: Seq[String],
    excludes: Seq[String]
) derives JsonRW

object JacocoTasks {

  private val Category = "Coverage"
  private val TestModuleTypes: Set[ModuleType] = Set(ModuleType.JAVA_TEST, ModuleType.SCALA_TEST)
  private val ModuleTypes: Set[ModuleType] = TestModuleTypes ++ Set(ModuleType.JAVA, ModuleType.SCALA)

  def all(config: Jacoco.JacocoPluginConfig, core: CoreTasks): Seq[PluginTask[?]] = {
    val pluginConfig = configTask(config)
    val classes = classesTask(config, pluginConfig, core)
    val test = testTask(classes, core)
    Seq(pluginConfig, classes, test, reportTask(config, pluginConfig, classes, test))
  }

  /** The other tasks depend on this task, so they run again in watch mode when the config changes. A hash, because the
    * config can hold secrets and task results are printed and stored on disk.
    */
  def configTask(config: Jacoco.JacocoPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("jacocoConfig")
      .withSupportedModuleTypes(ModuleTypes)
      .withDescription("Hash of the jacoco plugin config of the module")
      .withCategory(Category)
      .build(ctx => summon[Hashable[String]].hash(JacocoConfigNormalizer.normalize(ctx.module.id, config).toString))

  /** On a main module: its classes and sources. On any module: also those of the modules it depends on, so a test
    * module gets every module its tests cover.
    */
  def classesTask(
      config: Jacoco.JacocoPluginConfig,
      configTask: TaskRef[String],
      core: CoreTasks
  ): PluginTask[Seq[CoveredModule]] =
    TaskBuilder[Seq[CoveredModule]]("jacocoClasses")
      .withDescription("Classes and sources of the module and of the modules it depends on, for JaCoCo reports")
      .withCategory(Category)
      .withSupportedModuleTypes(ModuleTypes)
      .withTransitive(true)
      .dependsOn(core.compile)
      .dependsOn(core.sources)
      .dependsOn(configTask)
      .build { ctx =>
        val (compiled, sourceDirs, _) = ctx.depResults
        val moduleConfig = JacocoConfigNormalizer.normalize(ctx.module.id, config)
        val own = Option.when(!TestModuleTypes(ctx.module.`type`) && moduleConfig.enabled)(
          CoveredModule(ctx.module.id, compiled.classesDir, sourceDirs, moduleConfig.includes, moduleConfig.excludes)
        )
        (own.toSeq ++ ctx.transitiveResults.flatten.flatten).distinctBy(_.moduleId)
      }

  /** Runs a test module's tests with the JaCoCo agent; the result is the execution data file. */
  def testTask(classes: PluginTask[Seq[CoveredModule]], core: CoreTasks): PluginTask[os.Path] =
    TaskBuilder[os.Path]("jacocoTest")
      .withDescription("Run the tests with the JaCoCo agent, recording which code they execute")
      .withCategory(Category)
      .withSupportedModuleTypes(TestModuleTypes)
      .dependsOn(classes)
      .dependsOn(core.testClasses)
      .dependsOn(core.runClasspath)
      .build { ctx =>
        val (covered, tests, runClasspath) = ctx.depResults
        if covered.isEmpty then
          throw RuntimeException(s"Module ${ctx.module.id} depends on no module to measure coverage of")
        val agent = JacocoAgent.extract(ctx.out)
        val execFile = ctx.out / "jacoco.exec"
        os.remove(execFile, checkExists = false)
        val results = ctx.runTests(
          TestRequest(tests, runClasspath)
            .withArgs(ctx.args)
            .withExtraJvmOptions(Seq(JacocoAgent.jvmOption(agent, execFile)))
        )
        if !results.success then
          throw RuntimeException(s"${results.failed + results.errors} of ${results.total} test(s) failed")
        if !os.exists(execFile) then throw RuntimeException(s"The JaCoCo agent wrote no execution data to $execFile")
        execFile
      }

  /** Writes HTML, XML and CSV reports for the modules a test module covers. */
  def reportTask(
      config: Jacoco.JacocoPluginConfig,
      configTask: TaskRef[String],
      classes: PluginTask[Seq[CoveredModule]],
      test: PluginTask[os.Path]
  ): PluginTask[String] =
    TaskBuilder[String]("jacocoReport")
      .withDescription("Run the tests with JaCoCo and write HTML, XML and CSV coverage reports")
      .withCategory(Category)
      .withSupportedModuleTypes(TestModuleTypes)
      .dependsOn(classes)
      .dependsOn(test)
      .dependsOn(configTask)
      .build { ctx =>
        val (covered, execFile, _) = ctx.depResults
        val moduleConfig = JacocoConfigNormalizer.normalize(ctx.module.id, config)
        val summary = JacocoReport.write(ctx.module.id, covered, execFile, ctx.out)
        val message = summary.format(ctx.projectRoot)
        ctx.log.info(message)
        val failures = summary.belowMinimum(
          moduleConfig.minimumLineCoverage,
          moduleConfig.minimumBranchCoverage,
          moduleConfig.minimumInstructionCoverage
        )
        if failures.nonEmpty then throw RuntimeException(failures.mkString("\n"))
        message
      }
}
