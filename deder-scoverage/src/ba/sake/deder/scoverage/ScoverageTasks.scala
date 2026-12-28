package ba.sake.deder.scoverage

import ba.sake.tupson.JsonRW
import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.plugins.Scoverage

/** A module compiled with coverage instrumentation.
  *
  * @param classesDir
  *   the module's normal classes directory, which the instrumented classes shadow on the test classpath
  * @param instrumentedDir
  *   instrumented classes
  * @param dataDir
  *   statement metadata (written by the compiler) and measurements (written by tests)
  */
final case class InstrumentedModule(
    moduleId: String,
    scalaVersion: String,
    scoverageVersion: String,
    classesDir: os.Path,
    instrumentedDir: os.Path,
    dataDir: os.Path,
    sourceDirs: Seq[os.Path]
) derives JsonRW

object InstrumentedModule {
  // The coverage file lists every instrumented statement, so it changes whenever the instrumentation does.
  given Hashable[InstrumentedModule] = Hashable.by(m => (m.moduleId, m.dataDir / CoverageReport.CoverageFileName))
}

object ScoverageTasks {

  private val Category = "Coverage"

  def all(config: Scoverage.ScoveragePluginConfig, core: CoreTasks): Seq[PluginTask[?]] = {
    val compileConfig = configTask(config)
    val compile = compileTask(config, compileConfig, core)
    val test = testTask(compile, core)
    val reportConfig = reportConfigTask(config)
    Seq(compileConfig, reportConfig, compile, test, reportTask(config, compile, test, reportConfig))
  }

  /** The plugin config is not an input Deder tracks: the cached instrumented compile depends on this task, so it runs
    * again when the config changes.
    */
  def configTask(config: Scoverage.ScoveragePluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("scoverageConfig")
      .withDescription("The scoverage plugin config that changes the instrumented classes")
      .withCategory(Category)
      .withSupportedModuleTypes(Set(ModuleType.SCALA, ModuleType.SCALA_TEST))
      .build(ctx => compileSettings(ScoverageConfigNormalizer.normalize(ctx.module.id, config)))

  /** The config only the report uses, so it is written again in watch mode when the minimums change. */
  def reportConfigTask(config: Scoverage.ScoveragePluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("scoverageReportConfig")
      .withDescription("The scoverage plugin config that only the report uses")
      .withCategory(Category)
      .withSupportedModuleTypes(Set(ModuleType.SCALA_TEST))
      .build { ctx =>
        val resolved = ScoverageConfigNormalizer.normalize(ctx.module.id, config)
        s"minimumStatementCoverage=${resolved.minimumStatementCoverage} " +
          s"minimumBranchCoverage=${resolved.minimumBranchCoverage}"
      }

  /** Without the minimums: only the report uses them. */
  private[scoverage] def compileSettings(resolved: ResolvedScoverageConfig): String =
    s"enabled=${resolved.enabled} scoverageVersion=${resolved.scoverageVersion} " +
      s"excludedPackages=${resolved.excludedPackages} excludedFiles=${resolved.excludedFiles}"

  /** On a Scala module: compiles it with instrumentation. On any module: collects the instrumented modules it depends
    * on, so a test module gets every module its tests cover.
    */
  def compileTask(
      config: Scoverage.ScoveragePluginConfig,
      compileConfig: TaskRef[String],
      core: CoreTasks
  ): PluginTask[Seq[InstrumentedModule]] =
    TaskBuilder[Seq[InstrumentedModule]]("scoverageCompile")
      .withDescription("Compile the module with scoverage instrumentation, into its own directory")
      .withCategory(Category)
      .withSupportedModuleTypes(Set(ModuleType.SCALA, ModuleType.SCALA_TEST))
      .withTransitive(true)
      .dependsOn(core.sources)
      .dependsOn(core.sourceFiles)
      .dependsOn(core.compile)
      .dependsOn(core.compileClasspath)
      .dependsOn(core.scalaVersion)
      .dependsOn(core.scalacOptions)
      .dependsOn(core.scalacPlugins)
      .dependsOn(core.javaHome)
      .dependsOn(compileConfig)
      .buildCached { ctx =>
        val (sourceDirs, sourceFiles, compiled, compileClasspath, scalaVersion, scalacOptions, scalacPlugins, javaHome, _) =
          ctx.depResults
        val moduleConfig = ScoverageConfigNormalizer.normalize(ctx.module.id, config)
        val sources = sourceFiles.filter(p => p.ext == "scala" || p.ext == "java")
        val isTestModule = ctx.module.`type` == ModuleType.SCALA_TEST
        val own =
          if isTestModule || !moduleConfig.enabled || !sources.exists(_.ext == "scala") then None
          else {
            val instrumentedDir = ctx.out / "classes"
            val dataDir = ctx.out / "data"
            os.remove.all(instrumentedDir)
            os.remove.all(dataDir)
            os.makeDir.all(instrumentedDir)
            os.makeDir.all(dataDir)
            val isScala2 = !Instrumenter.isScala3(scalaVersion)
            def fetch(declarations: Seq[String]): Seq[os.Path] =
              ctx.fetchDependencies(FetchRequest(declarations.map(Dependency(_, scalaVersion))))
            val scoveragePlugin =
              if isScala2 then fetch(Instrumenter.scala2PluginDependencies(moduleConfig.scoverageVersion)) else Seq.empty
            val runtime =
              if isScala2 then fetch(Seq(Instrumenter.scala2RuntimeDependency(moduleConfig.scoverageVersion)))
              else Seq.empty
            // The normal classes directory provides classes of generated and Java sources, which are not instrumented.
            val classpath = (compileClasspath ++ Seq(compiled.classesDir) ++ runtime).distinct
            val args = Instrumenter.compilerArgs(
              scalaVersion = scalaVersion,
              config = moduleConfig,
              scalacOptions = scalacOptions,
              scalacPlugins = scalacPlugins,
              scoveragePlugin = scoveragePlugin,
              classpath = classpath,
              outputDir = instrumentedDir,
              dataDir = dataDir,
              sourceRoot = ctx.projectRoot,
              sources = sources
            )
            val compiler = fetch(Seq(Instrumenter.compilerDependency(scalaVersion)))
            val argfile = ctx.out / "compiler-args.txt"
            os.write.over(argfile, Instrumenter.argfileContent(args))
            val javaBin = javaHome.map(h => (h / "bin" / "java").toString).getOrElse("java")
            val command = Seq(javaBin, "-cp", compiler.mkString(java.io.File.pathSeparator),
              Instrumenter.compilerMainClass(scalaVersion), s"@$argfile")
            ctx.log.info(s"Compiling ${sources.size} source file(s) with scoverage instrumentation")
            val result = os.proc(command).call(cwd = ctx.projectRoot, check = false, mergeErrIntoOut = true)
            if result.exitCode != 0 then
              throw RuntimeException(s"Instrumented compilation failed:\n${result.out.text()}")
            Some(InstrumentedModule(ctx.module.id, scalaVersion, moduleConfig.scoverageVersion, compiled.classesDir,
              instrumentedDir, dataDir, sourceDirs))
          }
        (own.toSeq ++ ctx.transitiveResults.flatten.flatten).distinctBy(_.moduleId)
      }

  /** Runs a test module's tests with the instrumented classes in front of the normal ones. */
  def testTask(compile: PluginTask[Seq[InstrumentedModule]], core: CoreTasks): PluginTask[TestResults] =
    TaskBuilder[TestResults]("scoverageTest")
      .withDescription("Run the tests against the instrumented classes of the modules they depend on")
      .withCategory(Category)
      .withSupportedModuleTypes(Set(ModuleType.SCALA_TEST))
      .dependsOn(compile)
      .dependsOn(core.testClasses)
      .dependsOn(core.runClasspath)
      .build { ctx =>
        val (instrumented, tests, runClasspath) = ctx.depResults
        if instrumented.isEmpty then
          throw RuntimeException(
            s"Module ${ctx.module.id} depends on no instrumented Scala module: nothing to measure"
          )
        instrumented.foreach(m => CoverageReport.cleanMeasurements(m.dataDir))
        val classpath = testClasspath(runClasspath, instrumented)
        val runtime = instrumented.filterNot(m => Instrumenter.isScala3(m.scalaVersion)).distinctBy(_.scalaVersion)
          .flatMap { m =>
            ctx.fetchDependencies(FetchRequest(
              Seq(Dependency(Instrumenter.scala2RuntimeDependency(m.scoverageVersion), m.scalaVersion))
            ))
          }
        val results = ctx.runTests(TestRequest(tests, (classpath ++ runtime).distinct).withArgs(ctx.args))
        if !results.success then
          throw RuntimeException(s"${results.failed + results.errors} of ${results.total} test(s) failed")
        results
      }

  /** Puts each instrumented classes directory right before the normal classes directory it shadows. */
  private[scoverage] def testClasspath(runClasspath: Seq[os.Path], instrumented: Seq[InstrumentedModule]): Seq[os.Path] = {
    val byClassesDir = instrumented.map(m => m.classesDir -> m).toMap
    val missing = instrumented.filterNot(m => runClasspath.contains(m.classesDir))
    if missing.nonEmpty then
      throw RuntimeException(
        s"Classes of ${missing.map(_.moduleId).mkString(", ")} are not on the test classpath, so they cannot be replaced by instrumented ones"
      )
    runClasspath.flatMap(p => byClassesDir.get(p).map(m => Seq(m.instrumentedDir, p)).getOrElse(Seq(p)))
  }

  /** Writes HTML, scoverage XML and Cobertura reports for the modules a test module covers. */
  def reportTask(
      config: Scoverage.ScoveragePluginConfig,
      compile: PluginTask[Seq[InstrumentedModule]],
      test: PluginTask[TestResults],
      reportConfig: TaskRef[String]
  ): PluginTask[String] =
    TaskBuilder[String]("scoverageReport")
      .withDescription("Run the tests with coverage and write HTML, XML and Cobertura reports")
      .withCategory(Category)
      .withSupportedModuleTypes(Set(ModuleType.SCALA_TEST))
      .dependsOn(compile)
      .dependsOn(test)
      .dependsOn(reportConfig)
      .build { ctx =>
        val (instrumented, _, _) = ctx.depResults
        val moduleConfig = ScoverageConfigNormalizer.normalize(ctx.module.id, config)
        val summary = CoverageReport.write(instrumented, ctx.projectRoot, ctx.out)
        val message = summary.format(ctx.projectRoot)
        ctx.log.info(message)
        val failures = summary.belowMinimum(moduleConfig.minimumStatementCoverage, moduleConfig.minimumBranchCoverage)
        if failures.nonEmpty then throw RuntimeException(failures.mkString("\n"))
        message
      }
}
