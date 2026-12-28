package ba.sake.deder.play

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.{CompileOrder, DederModule, ModuleType, ScalaModule}
import ba.sake.deder.plugins.Play

private[play] object PlayTasks {

  private val category = "Play"

  /** Not test modules: one with the same root as the app would generate the app's router again. */
  private val moduleTypes = Set(ModuleType.SCALA)

  /** Everything besides the files that changes the output, so the cached generators run again when it changes. */
  def configTask(config: Play.PlayPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("playConfig")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("The play plugin config of the module")
      .withCategory(category)
      .build(ctx => PlaySettings.resolve(ctx.module.id, config).toString)

  def routesFilesTask(config: Play.PlayPluginConfig): PluginTask[Seq[os.Path]] =
    TaskBuilder
      .sourceFiles("playRoutesFiles")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Routes files read by playRoutes")
      .withCategory(category)
      .build { ctx =>
        val settings = PlaySettings.resolve(ctx.module.id, config)
        if settings.enabled then
          RoutesCodegen.collectRoutes(resolveDirs(ctx.projectRoot, ctx.module, settings.routesDirs))
        else Seq.empty
      }

  def routesTask(
      config: Play.PlayPluginConfig,
      routesFiles: TaskRef[Seq[os.Path]],
      playConfig: TaskRef[String],
      allDependencies: TaskRef[Seq[Dependency]]
  ): PluginTask[os.Path] =
    TaskBuilder
      .sourceGenerator("playRoutes")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Generates routers from Play routes files")
      .withCategory(category)
      .dependsOn(routesFiles)
      .dependsOn(playConfig)
      .dependsOn(allDependencies)
      .buildCached { ctx =>
        val (files, _, dependencies) = ctx.depResults
        val settings = PlaySettings.resolve(ctx.module.id, config)
        val out = ctx.out / "sources"
        os.remove.all(out)
        os.makeDir.all(out)
        if files.isEmpty then ctx.log.debug("No Play routes files, nothing to generate")
        else {
          checkPlayDependency(dependencies, settings.playVersion).foreach(ctx.log.warn)
          val module = ctx.module.asInstanceOf[ScalaModule]
          checkCompileOrder(module.compileOrder, settings).foreach(ctx.log.warn)
          val compilerClasspath =
            ctx.fetchDependencies(FetchRequest(
              Seq(Dependency(RoutesCodegen.compilerDependency(settings.playVersion), module.scalaVersion))
            ))
          try {
            val generated = RoutesCodegen.compile(compilerClasspath, files, out, settings)
            ctx.log.info(s"Play routes generated ${generated.size} files")
          } catch {
            case e: RoutesCodegenException => throw RuntimeException(s"Play routes error: ${e.getMessage}")
          }
        }
        out
      }

  def assetsFilesTask(config: Play.PlayPluginConfig): PluginTask[Seq[os.Path]] =
    TaskBuilder
      .sourceFiles("playAssetsFiles")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Static files read by playAssets")
      .withCategory(category)
      .build { ctx =>
        val settings = PlaySettings.resolve(ctx.module.id, config)
        if settings.enabled then PlayAssets.collect(resolveDirs(ctx.projectRoot, ctx.module, settings.assetsDirs))
        else Seq.empty
      }

  def assetsTask(
      config: Play.PlayPluginConfig,
      assetsFiles: TaskRef[Seq[os.Path]],
      playConfig: TaskRef[String],
      allDependencies: TaskRef[Seq[Dependency]]
  ): PluginTask[os.Path] =
    TaskBuilder
      .resourceGenerator("playAssets")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Adds static files to the module's resources, in public/")
      .withCategory(category)
      .dependsOn(assetsFiles)
      .dependsOn(playConfig)
      .dependsOn(allDependencies)
      .buildCached { ctx =>
        val (_, _, dependencies) = ctx.depResults
        val settings = PlaySettings.resolve(ctx.module.id, config)
        val out = ctx.out / "resources"
        os.remove.all(out)
        os.makeDir.all(out)
        // `public` is a common name: leave it alone in modules that do not use Play
        if settings.enabled && usesPlay(dependencies) then {
          val count = PlayAssets.copy(resolveDirs(ctx.projectRoot, ctx.module, settings.assetsDirs), out)
          ctx.log.debug(s"Copied $count Play assets")
        }
        out
      }

  /** A warning when the module cannot compile the generated routers, which need Play. */
  def checkPlayDependency(dependencies: Seq[Dependency], playVersion: String): Option[String] = {
    Option.unless(usesPlay(dependencies))(
      "The module has no Play dependency, the generated routers need one, " +
        s"""e.g. "org.playframework::play-server:$playVersion""""
    )
  }

  def usesPlay(dependencies: Seq[Dependency]): Boolean =
    dependencies.exists(_.declaration.split(':').head.trim == "org.playframework")

  /** A warning when the reverse router cannot compile: its `routes.java` uses the generated Scala classes. */
  def checkCompileOrder(compileOrder: CompileOrder, settings: PlaySettings): Option[String] =
    Option.when(settings.reverseRouter && compileOrder == CompileOrder.JAVA_THEN_SCALA)(
      "The generated routes.java needs Scala classes, " +
        """set compileOrder = "mixed" in the module (or reverseRouter = false in the play plugin)"""
    )

  private def resolveDirs(projectRoot: os.Path, module: DederModule, dirs: Seq[String]): Seq[os.Path] = {
    val root =
      if module.root == "." || module.root.isEmpty then projectRoot else projectRoot / os.RelPath(module.root)
    dirs.map(os.Path(_, root))
  }
}
