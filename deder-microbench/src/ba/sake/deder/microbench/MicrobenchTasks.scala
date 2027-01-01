package ba.sake.deder.microbench

import ba.sake.deder.plugin.*
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.plugins.Microbench

private[microbench] object MicrobenchTasks {

  private val category = "Microbench"
  private val supportedModuleTypes = Set(ModuleType.SCALA, ModuleType.SCALA_NATIVE, ModuleType.SCALA_JS)

  /** The other tasks depend on this task, so they run again in watch mode when the config changes. A hash, because the
    * config can hold secrets and task results are printed and stored on disk.
    */
  def configTask(config: Microbench.MicrobenchPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("microbenchConfig")
      .withSupportedModuleTypes(supportedModuleTypes)
      .withDescription("Hash of the microbench plugin config of the module")
      .withCategory(category)
      .build(ctx => summon[Hashable[String]].hash(MicrobenchSettings.forModule(ctx.module.id, config).toString))

  /** Writes `microbench.generated.BenchmarkMain`, listing the benchmark classes found in the module sources. */
  def generateTask(
      config: Microbench.MicrobenchPluginConfig,
      configTask: TaskRef[String],
      core: CoreTasks
  ): PluginTask[os.Path] =
    TaskBuilder.sourceGenerator("microbenchGenerate").withSupportedModuleTypes(supportedModuleTypes).withCategory(category)
      .withDescription("Generate the Scala Microbenchmark Harness entry point")
      .dependsOn(core.sourceFiles)
      .dependsOn(core.compileClasspath)
      .dependsOn(configTask)
      .build { ctx =>
        val (sourceFiles, classpath, _) = ctx.depResults
        val settings = MicrobenchSettings.forModule(ctx.module.id, config)
        val out = ctx.out / "sources"
        os.remove.all(out)
        os.makeDir.all(out)
        if settings.enabled then {
          // The generated entry point calls the library; fail here rather than with a compile error.
          if !MicrobenchSettings.hasLibrary(classpath, settings.microbenchVersion) then {
            val message =
              s"Add io.github.wojciechmazur::microbench::${settings.microbenchVersion} to module ${ctx.module.id} " +
                "dependencies with deps { ...microbench.deps() }"
            ctx.log.error(message)
            throw IllegalArgumentException(message)
          }
          val sources = sourceFiles.filter(p => p.ext == "scala" && os.isFile(p))
            .map(p => p.relativeTo(ctx.projectRoot).toString -> os.read(p))
          val (found, warnings) = BenchmarkScanner.benchmarkClasses(sources)
          warnings.foreach(w => ctx.log.warn(w))
          val classes =
            (found ++ settings.benchmarkClasses).distinct.filterNot(settings.excludedClasses.contains).sorted
          if classes.isEmpty then
            ctx.log.warn("No benchmark classes found")
          val file = out / EntryPoint.packageName.split('.').toSeq / s"${EntryPoint.objectName}.scala"
          os.write(file, EntryPoint.source(classes), createFolders = true)
        }
        out
      }

  /** One `microbenchRun` / `microbenchList` per platform; Deder picks the one matching the module type. */
  def runTasks(
      params: PluginContext,
      config: Microbench.MicrobenchPluginConfig,
      configTask: TaskRef[String]
  ): Seq[PluginTask[?]] =
    for {
      (name, list) <- Seq("microbenchRun" -> false, "microbenchList" -> true)
      task <- Seq(
        jvmTask(name, list, config, configTask, params.coreTasks),
        nativeTask(name, list, config, configTask, params),
        jsTask(name, list, config, configTask, params)
      )
    } yield task

  private def description(list: Boolean): String =
    if list then "List benchmarks of the Scala Microbenchmark Harness"
    else "Run benchmarks with the Scala Microbenchmark Harness; arguments after -- are JMH options"

  private def benchmarkArgs(list: Boolean, args: Seq[String]): Seq[String] = if list then "-l" +: args else args

  private def requireEnabled(settings: MicrobenchSettings, moduleId: String): Unit =
    require(settings.enabled, s"Microbench is disabled for module $moduleId")

  /** Scala Native and Scala.js link the module's main class, which must be the generated entry point. */
  private def requireEntryPoint(mainClass: Option[String], moduleId: String): Unit =
    require(
      mainClass.contains(EntryPoint.mainClass),
      s"Module $moduleId links main class ${mainClass.getOrElse("<none>")}; " +
        s"""set mainClass = "${EntryPoint.mainClass}" or remove the other main methods"""
    )

  private def jvmTask(
      name: String,
      list: Boolean,
      config: Microbench.MicrobenchPluginConfig,
      configTask: TaskRef[String],
      core: CoreTasks
  ): PluginTask[Seq[String]] =
    TaskBuilder[Seq[String]](name)
      .withSingleton(true)
      .withSupportedModuleTypes(Set(ModuleType.SCALA))
      .withCategory(category)
      .withDescription(description(list))
      .dependsOn(core.compile)
      .dependsOn(core.runClasspath)
      .dependsOn(core.javaHome)
      .dependsOn(configTask)
      .build { ctx =>
        val (_, classpath, javaHome, _) = ctx.depResults
        val settings = MicrobenchSettings.forModule(ctx.module.id, config)
        requireEnabled(settings, ctx.module.id)
        val javaBin = javaHome.map(home => (home / "bin" / "java").toString).getOrElse("java")
        val cp = classpath.map(_.toString).mkString(java.io.File.pathSeparator)
        val command = Seq(javaBin) ++ settings.jvmOptions ++ Seq("-cp", cp, EntryPoint.mainClass) ++
          benchmarkArgs(list, ctx.args)
        ctx.runSubprocess(SubprocessRequest(command))
        command
      }

  private def nativeTask(
      name: String,
      list: Boolean,
      config: Microbench.MicrobenchPluginConfig,
      configTask: TaskRef[String],
      params: PluginContext
  ): PluginTask[Seq[String]] =
    TaskBuilder[Seq[String]](name)
      .withSingleton(true)
      .withSupportedModuleTypes(Set(ModuleType.SCALA_NATIVE))
      .withCategory(category)
      .withDescription(description(list))
      .dependsOn(params.coreTasks.mainClass)
      // Release-full mode with full LTO, whatever the module's own `mode` is.
      .dependsOn(params.scalaNativeTasks.fullNativeLink)
      .dependsOn(configTask)
      .build { ctx =>
        val (mainClass, linked, _) = ctx.depResults
        val settings = MicrobenchSettings.forModule(ctx.module.id, config)
        requireEnabled(settings, ctx.module.id)
        requireEntryPoint(mainClass, ctx.module.id)
        val command = linked.executable.toString +: benchmarkArgs(list, ctx.args)
        ctx.runSubprocess(SubprocessRequest(command))
        command
      }

  private def jsTask(
      name: String,
      list: Boolean,
      config: Microbench.MicrobenchPluginConfig,
      configTask: TaskRef[String],
      params: PluginContext
  ): PluginTask[Seq[String]] =
    TaskBuilder[Seq[String]](name)
      .withSingleton(true)
      .withSupportedModuleTypes(Set(ModuleType.SCALA_JS))
      .withCategory(category)
      .withDescription(description(list))
      .dependsOn(params.coreTasks.mainClass)
      // Optimized output with production semantics.
      .dependsOn(params.scalaJsTasks.fullLinkJs)
      .dependsOn(configTask)
      .build { ctx =>
        val (mainClass, linked, _) = ctx.depResults
        val settings = MicrobenchSettings.forModule(ctx.module.id, config)
        requireEnabled(settings, ctx.module.id)
        requireEntryPoint(mainClass, ctx.module.id)
        val module = linkedModule(linked.outputDir)
        val args = benchmarkArgs(list, ctx.args)
        // `-gc true` makes the harness call `gc()`, which Node.js only exposes on request.
        val collects = args.sliding(2).contains(Seq("-gc", "true"))
        val exposeGc = Option.when(collects && !settings.nodeOptions.contains("--expose-gc"))("--expose-gc")
        // The SMH runtime relaunches itself under its Node.js host, which needs the module path as argv[1].
        val command = Seq(settings.node) ++ settings.nodeOptions ++ exposeGc ++ Seq(module.toString) ++ args
        ctx.runSubprocess(SubprocessRequest(command))
        command
      }

  private[microbench] def linkedModule(linkedDir: os.Path): os.Path =
    Seq("main.js", "main.mjs")
      .map(linkedDir / _)
      .find(os.isFile)
      .getOrElse(throw RuntimeException(s"No linked main.js or main.mjs in $linkedDir"))
}
