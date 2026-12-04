package ba.sake.deder.microbench

import ba.sake.deder.*
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.plugins.Microbench

private[microbench] object MicrobenchTasks {

  private val category = "Microbench"
  private val supportedModuleTypes = Set(ModuleType.SCALA, ModuleType.SCALA_NATIVE, ModuleType.SCALA_JS)

  /** Writes `microbench.generated.BenchmarkMain`, listing the benchmark classes found in the module sources. */
  def generateTask(config: Microbench.MicrobenchPluginConfig, core: CoreTasksApi): AbstractTask[DederPath] =
    TaskBuilder
      .make[DederPath](
        name = "microbenchGenerate",
        supportedModuleTypes = supportedModuleTypes,
        category = category,
        kind = TaskKind.SourceGenerator
      )
      .withDescription("Generate the Scala Microbenchmark Harness entry point")
      .dependsOn(core.sourceFilesTask)
      .dependsOn(core.compileClasspathTask)
      .build { ctx =>
        val (sourceFiles, classpath) = ctx.depResults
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
            ctx.notifications.add(ServerNotification.logError(message, Some(ctx.module.id)))
            throw IllegalArgumentException(message)
          }
          val sources = sourceFiles.map(_.absPath).filter(p => p.ext == "scala" && os.isFile(p)).map(os.read(_))
          val (found, warnings) = BenchmarkScanner.benchmarkClasses(sources)
          warnings.foreach(w => ctx.notifications.add(ServerNotification.logWarning(w, Some(ctx.module.id))))
          val classes =
            (found ++ settings.benchmarkClasses).distinct.filterNot(settings.excludedClasses.contains).sorted
          if classes.isEmpty then
            ctx.notifications.add(
              ServerNotification.logWarning("No benchmark classes found", Some(ctx.module.id))
            )
          val file = out / EntryPoint.packageName.split('.').toSeq / s"${EntryPoint.objectName}.scala"
          os.write(file, EntryPoint.source(classes), createFolders = true)
        }
        DederPath(out)
      }

  /** One `microbenchRun` / `microbenchList` per platform; Deder picks the one matching the module type. */
  def runTasks(params: PluginInitParams, config: Microbench.MicrobenchPluginConfig): Seq[AbstractTask[?]] =
    for {
      (name, list) <- Seq("microbenchRun" -> false, "microbenchList" -> true)
      task <- Seq(
        jvmTask(name, list, config, params.coreTasks),
        nativeTask(name, list, config, params),
        jsTask(name, list, config, params)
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
      core: CoreTasksApi
  ): AbstractTask[Seq[String]] =
    TaskBuilder
      .make[Seq[String]](name, singleton = true, supportedModuleTypes = Set(ModuleType.SCALA), category = category)
      .withDescription(description(list))
      .dependsOn(core.compileTask)
      .dependsOn(core.runClasspathTask)
      .dependsOn(core.javaHomeTask)
      .build { ctx =>
        val (compiled, classpath, javaHome) = ctx.depResults
        val settings = MicrobenchSettings.forModule(ctx.module.id, config)
        requireEnabled(settings, ctx.module.id)
        require(compiled.success, s"Compilation failed for module ${ctx.module.id}")
        val javaBin = javaHome.map(home => (home / "bin" / "java").toString).getOrElse("java")
        val cp = classpath.map(_.toString).mkString(java.io.File.pathSeparator)
        val command = Seq(javaBin) ++ settings.jvmOptions ++ Seq("-cp", cp, EntryPoint.mainClass) ++
          benchmarkArgs(list, ctx.args)
        ctx.notifications.add(ServerNotification.RunSubprocess(command, Map.empty, ctx.watch))
        command
      }

  private def nativeTask(
      name: String,
      list: Boolean,
      config: Microbench.MicrobenchPluginConfig,
      params: PluginInitParams
  ): AbstractTask[Seq[String]] =
    TaskBuilder
      .make[Seq[String]](
        name,
        singleton = true,
        supportedModuleTypes = Set(ModuleType.SCALA_NATIVE),
        category = category
      )
      .withDescription(description(list))
      .dependsOn(params.coreTasks.finalMainClassTask)
      // Release-full mode with full LTO, whatever the module's own `mode` is.
      .dependsOn(params.snTasks.fullNativeLinkTask)
      .build { ctx =>
        val (mainClass, binary) = ctx.depResults
        val settings = MicrobenchSettings.forModule(ctx.module.id, config)
        requireEnabled(settings, ctx.module.id)
        requireEntryPoint(mainClass, ctx.module.id)
        val command = binary.absPath.toString +: benchmarkArgs(list, ctx.args)
        ctx.notifications.add(ServerNotification.RunSubprocess(command, Map.empty, ctx.watch))
        command
      }

  private def jsTask(
      name: String,
      list: Boolean,
      config: Microbench.MicrobenchPluginConfig,
      params: PluginInitParams
  ): AbstractTask[Seq[String]] =
    TaskBuilder
      .make[Seq[String]](name, singleton = true, supportedModuleTypes = Set(ModuleType.SCALA_JS), category = category)
      .withDescription(description(list))
      .dependsOn(params.coreTasks.finalMainClassTask)
      // Optimized output with production semantics.
      .dependsOn(params.sjsTasks.fullLinkJsTask)
      .build { ctx =>
        val (mainClass, linkedDir) = ctx.depResults
        val settings = MicrobenchSettings.forModule(ctx.module.id, config)
        requireEnabled(settings, ctx.module.id)
        requireEntryPoint(mainClass, ctx.module.id)
        val module = linkedModule(linkedDir.absPath)
        val args = benchmarkArgs(list, ctx.args)
        // `-gc true` makes the harness call `gc()`, which Node.js only exposes on request.
        val collects = args.sliding(2).contains(Seq("-gc", "true"))
        val exposeGc = Option.when(collects && !settings.nodeOptions.contains("--expose-gc"))("--expose-gc")
        // The SMH runtime relaunches itself under its Node.js host, which needs the module path as argv[1].
        val command = Seq(settings.node) ++ settings.nodeOptions ++ exposeGc ++ Seq(module.toString) ++ args
        ctx.notifications.add(ServerNotification.RunSubprocess(command, Map.empty, ctx.watch))
        command
      }

  private[microbench] def linkedModule(linkedDir: os.Path): os.Path =
    Seq("main.js", "main.mjs")
      .map(linkedDir / _)
      .find(os.isFile)
      .getOrElse(throw RuntimeException(s"No linked main.js or main.mjs in $linkedDir"))
}
