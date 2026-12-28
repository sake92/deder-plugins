package ba.sake.deder.twirl

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.{DederModule, ModuleType, ScalaModule}
import ba.sake.deder.plugins.Twirl

private[twirl] object TwirlTasks {

  private val category = "Twirl"

  /** twirl-api is published for the JVM and Scala.js, not for Scala Native. */
  private val moduleTypes = Set(ModuleType.SCALA, ModuleType.SCALA_TEST, ModuleType.SCALA_JS, ModuleType.SCALA_JS_TEST)

  /** Groups of twirl-api, and of Play, which depends on it. */
  private val twirlOrgs = Set("org.playframework.twirl", "org.playframework", "com.typesafe.play")

  def sourceFilesTask(config: Twirl.TwirlPluginConfig): PluginTask[Seq[os.Path]] =
    TaskBuilder
      .sourceFiles("twirlSourceFiles")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Twirl templates read by twirlGenerate")
      .withCategory(category)
      .build { ctx =>
        val settings = TwirlSettings.forModule(ctx.module, config)
        if !settings.enabled then Seq.empty
        else
          TwirlCodegen.collectTemplates(inputDirs(ctx.projectRoot, ctx.module, settings), settings.formats).map(_.file)
      }

  /** Everything besides the templates that changes the generated code, so the cached generator runs again when it
    * changes. A String: derived JSON codecs in plugins need Deder 0.26.0 or newer.
    */
  def configTask(config: Twirl.TwirlPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("twirlConfig")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("The twirl plugin config of the module")
      .withCategory(category)
      .build { ctx =>
        s"${TwirlSettings.forModule(ctx.module, config)} scalaVersion=${scalaVersion(ctx.module)}"
      }

  def sourceGeneratorTask(
      config: Twirl.TwirlPluginConfig,
      sourceFiles: TaskRef[Seq[os.Path]],
      codegenConfig: TaskRef[String],
      allDependencies: TaskRef[Seq[Dependency]]
  ): PluginTask[os.Path] =
    TaskBuilder
      .sourceGenerator("twirlGenerate")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Generates Scala code from Twirl templates")
      .withCategory(category)
      .dependsOn(sourceFiles)
      .dependsOn(codegenConfig)
      .dependsOn(allDependencies)
      .buildCached { ctx =>
        val (files, _, dependencies) = ctx.depResults
        val settings = TwirlSettings.forModule(ctx.module, config)
        val out = ctx.out / "sources"
        os.remove.all(out)
        os.makeDir.all(out)
        if !settings.enabled then ctx.log.debug("Twirl codegen is disabled")
        else if files.isEmpty then
          ctx.log.debug(s"No Twirl templates in ${settings.inputDirs.mkString(", ")}, nothing to generate")
        else {
          checkTwirlDependency(dependencies, settings.twirlVersion).foreach(ctx.log.warn)
          val templates =
            TwirlCodegen.collectTemplates(inputDirs(ctx.projectRoot, ctx.module, settings), settings.formats)
          val compilerClasspath =
            ctx.fetchDependencies(FetchRequest(
              Seq(Dependency(TwirlCodegen.compilerDependency(settings.twirlVersion), scalaVersion(ctx.module)))
            ))
          try {
            val generated =
              TwirlCodegen.compile(compilerClasspath, templates, out, settings, scalaVersion(ctx.module))
            ctx.log.info(s"Twirl generated ${generated.size} files")
          } catch {
            case e: TwirlCodegenException => throw RuntimeException(s"Twirl template error: ${e.getMessage}")
          }
        }
        out
      }

  /** A warning when the module cannot compile the generated code: it needs twirl-api, directly or through Play. */
  def checkTwirlDependency(dependencies: Seq[Dependency], twirlVersion: String): Option[String] = {
    val hasTwirl = dependencies.exists(d => twirlOrgs.contains(d.declaration.split(':').head.trim))
    Option.unless(hasTwirl)(
      s"""The module has no Twirl dependency, the generated code needs one, e.g. "org.playframework.twirl::twirl-api:$twirlVersion""""
    )
  }

  private def scalaVersion(module: DederModule): String = module.asInstanceOf[ScalaModule].scalaVersion

  private def inputDirs(projectRoot: os.Path, module: DederModule, settings: TwirlSettings): Seq[os.Path] = {
    val root =
      if module.root == "." || module.root.isEmpty then projectRoot else projectRoot / os.RelPath(module.root)
    settings.inputDirs.map(dir => os.Path(dir, root))
  }
}
