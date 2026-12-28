package ba.sake.deder.sourcegen

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.{DederModule, ModuleType, ScalaModule, ScalaTestModule}
import ba.sake.deder.plugins.Sourcegen

object SourcegenGenerationTasks:

  // Set.empty means "all module types" (JAVA, SCALA, SCALA_JS, SCALA_NATIVE, and their test variants)
  private val allModuleTypes: Set[ModuleType] = Set.empty

  private def resolveModuleRoot(projectRoot: os.Path, module: DederModule): os.Path =
    if module.root == "." || module.root.isEmpty then projectRoot
    else projectRoot / os.RelPath(module.root)

  def scriptSourceFilesTask(config: Sourcegen.SourcegenPluginConfig): PluginTask[Seq[os.Path]] =
    TaskBuilder
      .sourceFiles("sourcegenDiscoverScripts")
      .withSupportedModuleTypes(allModuleTypes)
      .withDescription("Discovered sourcegen .scala scripts for the module")
      .withCategory("Sourcegen")
      .build { ctx =>
        val resolved = SourcegenConfigNormalizer.normalize(ctx.module, config)
        if !resolved.enabled then Seq.empty
        else
          val moduleRoot = resolveModuleRoot(ctx.projectRoot, ctx.module)
          val scriptsDir = moduleRoot / os.RelPath(resolved.scriptsDir)
          if os.exists(scriptsDir) then os.walk(scriptsDir).filter(_.ext == "scala")
          else Seq.empty
      }

  /** The plugin config is not an input Deder tracks: the cached generator depends on this task, so it runs again when
    * the config changes.
    */
  def configTask(config: Sourcegen.SourcegenPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("sourcegenConfig")
      .withSupportedModuleTypes(allModuleTypes)
      .withDescription("Hash of the sourcegen plugin config of the module")
      .withCategory("Sourcegen")
      .build { ctx =>
        val resolved = SourcegenConfigNormalizer.normalize(ctx.module, config)
        configHash(resolved, generatorScalaVersion(ctx.module, resolved))
      }

  /** A hash, because `extra` can hold secrets and task results are printed and stored on disk. */
  private[sourcegen] def configHash(resolved: ResolvedModuleConfig, scalaVersion: String): String =
    summon[Hashable[String]].hash(s"$resolved scalaVersion=$scalaVersion")

  /** The configured Scala version, else the module's own. */
  private def generatorScalaVersion(module: DederModule, resolved: ResolvedModuleConfig): String =
    resolved.scalaVersion.getOrElse {
      module match
        case m: ScalaTestModule => m.scalaVersion
        case m: ScalaModule => m.scalaVersion
        case _ => "3.7.4"
    }

  /** Empties the task's output directory, so classes and sources of deleted scripts do not stay around, and returns
    * the directory for generated sources.
    */
  private[sourcegen] def prepareOutput(out: os.Path): os.Path =
    os.remove.all(out)
    val sourceOut = out / "sources"
    os.makeDir.all(sourceOut)
    sourceOut

  def sourceGeneratorTask(
      config: Sourcegen.SourcegenPluginConfig,
      scriptsTask: TaskRef[Seq[os.Path]],
      configTask: TaskRef[String],
      allDependenciesTask: TaskRef[Seq[Dependency]]
  ): PluginTask[os.Path] =
    TaskBuilder.sourceGenerator("sourcegenGenerate").withSupportedModuleTypes(allModuleTypes).withCategory("Sourcegen")
      .dependsOn(scriptsTask)
      .dependsOn(configTask)
      .dependsOn(allDependenciesTask)
      .buildCached { ctx =>
        val (scriptPaths, _, _) = ctx.depResults
        val resolved = SourcegenConfigNormalizer.normalize(ctx.module, config)
        val sourceOut = prepareOutput(ctx.out)

        if !resolved.enabled || scriptPaths.isEmpty then sourceOut
        else
          ctx.log.info(s"Sourcegen: discovered ${scriptPaths.size} script(s)")

          // Resolve user-specified generator dependencies
          val scalaVer = generatorScalaVersion(ctx.module, resolved)

          val userDeps = resolved.deps.map(d => Dependency(d, scalaVer))
          def fetch(dependencies: Seq[Dependency]): Seq[os.Path] = ctx.fetchDependencies(FetchRequest(dependencies))
          val generatorJars = fetch(userDeps)
          val compilerJars = ScriptCompiler.resolveCompilerClasspath(fetch, scalaVer, ctx.log)

          // Compile scripts
          val compiledOut = ctx.out / "classes"
          os.makeDir.all(compiledOut)

          val scriptFiles = scriptPaths
          // The compiler's own library comes first: the one of an older Scala version lacks what it needs
          val scalaLibrary = ScriptCompiler.resolveScalaLibrary(fetch)
          val fullClasspath = (scalaLibrary ++ generatorJars ++ compilerJars).distinct

          ScriptCompiler.compile(scriptFiles, fullClasspath, compiledOut, ctx.log) match
            case Left(error) =>
              ctx.log.error(error)
              throw new RuntimeException(s"Sourcegen script compilation failed: $error")
            case Right(_) =>
              ctx.log.info("Sourcegen: compilation successful")

          // Write config
          val moduleRoot = resolveModuleRoot(ctx.projectRoot, ctx.module).toString
          val moduleTypeStr = ctx.module.`type`.toString.toLowerCase
          val configFile = ScriptRunner.writeConfig(
            sourceOut, resolved, ctx.module.id, moduleRoot, scalaVer, moduleTypeStr
          )

          // Run scripts
          ScriptRunner.runScripts(compiledOut, fullClasspath, configFile, ctx.projectRoot, ctx.log.info)

          sourceOut
      }
