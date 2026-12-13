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

  def sourceGeneratorTask(
      config: Sourcegen.SourcegenPluginConfig,
      scriptsTask: TaskRef[Seq[os.Path]],
      allDependenciesTask: TaskRef[Seq[Dependency]]
  ): PluginTask[os.Path] =
    TaskBuilder.sourceGenerator("sourcegenGenerate").withSupportedModuleTypes(allModuleTypes).withCategory("Sourcegen")
      .dependsOn(scriptsTask)
      .dependsOn(allDependenciesTask)
      .buildCached { ctx =>
        val (scriptPaths, allDeps) = ctx.depResults
        val resolved = SourcegenConfigNormalizer.normalize(ctx.module, config)

        if !resolved.enabled || scriptPaths.isEmpty then ctx.out
        else
          ctx.log.info(s"Sourcegen: discovered ${scriptPaths.size} script(s)")

          // Resolve user-specified generator dependencies
          val scalaVer = resolved.scalaVersion.getOrElse {
            // Fall back to the module's own Scala version if not specified
            ctx.module match
              case m: ScalaTestModule => m.scalaVersion
              case m: ScalaModule => m.scalaVersion
              case _ => "3.7.4"
          }

          val userDeps = resolved.deps.map(d => Dependency(d, scalaVer))
          val generatorJars = ctx.fetchDependencies(userDeps)
          val compilerJars = ScriptCompiler.resolveCompilerClasspath(ctx.fetchDependencies, scalaVer, ctx.log)

          // Compile scripts
          val compiledOut = ctx.out / "classes"
          os.makeDir.all(compiledOut)

          val scriptFiles = scriptPaths
          val fullClasspath = (generatorJars ++ compilerJars).map(_.toString).mkString(":")

          ScriptCompiler.compile(scriptFiles, fullClasspath, compiledOut, ctx.log) match
            case Left(error) =>
              ctx.log.error(error)
              throw new RuntimeException(s"Sourcegen script compilation failed: $error")
            case Right(_) =>
              ctx.log.info("Sourcegen: compilation successful")

          // Prepare output directory and write config
          val sourceOut = ctx.out / "sources"
          os.makeDir.all(sourceOut)

          val moduleRoot = resolveModuleRoot(ctx.projectRoot, ctx.module).toString
          val moduleTypeStr = ctx.module.`type`.toString.toLowerCase
          val configFile = ScriptRunner.writeConfig(
            sourceOut, resolved, ctx.module.id, moduleRoot, scalaVer, moduleTypeStr
          )

          // Run scripts
          val runClasspath = fullClasspath + ":" + compiledOut.toString
          ScriptRunner.runScripts(compiledOut, runClasspath, configFile, ctx.log)

          sourceOut
      }
