package ba.sake.deder.javaformat

import ba.sake.deder.plugin.*
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.plugins.Javaformat

private[javaformat] object JavaFormatTasks {

  private val category = "Java Format"

  private val moduleTypes = Set(ModuleType.JAVA, ModuleType.JAVA_TEST, ModuleType.SCALA, ModuleType.SCALA_TEST)

  /** The other tasks depend on this one, so they run again when the config changes. */
  def configTask(config: Javaformat.JavaFormatPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("javaFormatConfig")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("The java-format plugin config of the module")
      .withCategory(category)
      .build(ctx => JavaFormatSettings.resolve(ctx.module.id, config).toString)

  def formatTask(
      config: Javaformat.JavaFormatPluginConfig,
      configTask: TaskRef[String],
      core: CoreTasks
  ): PluginTask[String] =
    TaskBuilder[String]("javaFormat")
      .withSupportedModuleTypes(moduleTypes)
      .withCategory(category)
      .withDescription("Format Java source files")
      .dependsOn(core.sourceFiles)
      .dependsOn(configTask)
      .build { ctx =>
        run(ctx, ctx.depResults._1, config) { (formatter, files) =>
          val changed = formatter.format(files)
          changed.foreach(file => ctx.log.info(s"Formatted ${file.relativeTo(ctx.projectRoot)}"))
          s"Formatted ${changed.size} of ${files.size} Java file(s)"
        }
      }

  def checkTask(
      config: Javaformat.JavaFormatPluginConfig,
      configTask: TaskRef[String],
      core: CoreTasks
  ): PluginTask[String] =
    TaskBuilder[String]("javaFormatCheck")
      .withSupportedModuleTypes(moduleTypes)
      .withCategory(category)
      .withDescription("Check that Java source files are formatted")
      .dependsOn(core.sourceFiles)
      .dependsOn(configTask)
      .buildCached { ctx =>
        run(ctx, ctx.depResults._1, config) { (formatter, files) =>
          val unformatted = formatter.check(files)
          if unformatted.nonEmpty then {
            val list = unformatted.map(file => s"  ${file.relativeTo(ctx.projectRoot)}").mkString("\n")
            ctx.log.error(s"${unformatted.size} Java file(s) are not formatted:\n$list")
            throw RuntimeException(
              s"${unformatted.size} Java file(s) of module ${ctx.module.id} are not formatted; run javaFormat to fix them"
            )
          }
          s"All ${files.size} Java file(s) are formatted"
        }
      }

  private def run(ctx: TaskContext[?], sourceFiles: Seq[os.Path], config: Javaformat.JavaFormatPluginConfig)(
      action: (FormatterRun, Seq[os.Path]) => String
  ): String = {
    val settings = JavaFormatSettings.resolve(ctx.module.id, config)
    if !settings.enabled then {
      ctx.log.info(s"java-format plugin is disabled for module ${ctx.module.id}")
      "Disabled"
    } else {
      val files = settings.select(sourceFiles, os.Path(ctx.module.root, ctx.projectRoot))
      if files.isEmpty then "No Java files"
      else {
        val classpath = ctx.fetchDependencies(FetchRequest(Seq(Dependency(settings.dependency, ""))))
        action(FormatterRun(settings, classpath, ctx.projectRoot, ctx.out), files)
      }
    }
  }
}
