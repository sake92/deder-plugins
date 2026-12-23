package ba.sake.deder.header

import java.nio.file.{FileSystems, PathMatcher}
import ba.sake.deder.plugin.*
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.plugins.Header

private[header] object HeaderTasks {

  private val ModuleTypes: Set[ModuleType] = Set(
    ModuleType.JAVA,
    ModuleType.JAVA_TEST,
    ModuleType.SCALA,
    ModuleType.SCALA_TEST,
    ModuleType.SCALA_JS,
    ModuleType.SCALA_JS_TEST,
    ModuleType.SCALA_NATIVE,
    ModuleType.SCALA_NATIVE_TEST
  )

  /** A source file and its content with the header, if that differs. */
  final case class Change(file: os.Path, updated: String)

  /** Files of `sourceFiles` whose header is missing or outdated, or None when the plugin is disabled for the module.
    */
  def changes(
      moduleId: String,
      moduleRoot: os.Path,
      sourceFiles: Seq[os.Path],
      config: Header.HeaderPluginConfig
  ): Option[Seq[Change]] = {
    val resolved = HeaderConfigNormalizer.normalize(moduleId, config)
    Option.when(resolved.enabled) {
      val editor = resolved.headerText
        .flatMap(HeaderEditor(resolved.commentStyle, _))
        .fold(error => throw IllegalArgumentException(s"Header plugin config for module $moduleId: $error"), identity)
      val excludes = resolved.excludes.map(glob => FileSystems.getDefault.getPathMatcher(s"glob:$glob"))
      sourceFiles
        .filter(os.isFile)
        .filterNot(file => isExcluded(file, moduleRoot, excludes))
        .sortBy(_.toString)
        .flatMap(file => editor.update(os.read(file)).map(Change(file, _)))
    }
  }

  private def isExcluded(file: os.Path, moduleRoot: os.Path, excludes: Seq[PathMatcher]): Boolean =
    file.startsWith(moduleRoot) && {
      val relative = file.relativeTo(moduleRoot).toNIO
      excludes.exists(_.matches(relative))
    }

  private def moduleRoot(ctx: TaskContext[?]): os.Path =
    os.Path(ctx.module.root, ctx.projectRoot)

  def checkTask(config: Header.HeaderPluginConfig, core: CoreTasks): PluginTask[String] =
    TaskBuilder[String]("headerCheck")
      .withSupportedModuleTypes(ModuleTypes)
      .withCategory("Header")
      .withDescription("Check that every source file starts with the license header")
      .dependsOn(core.sourceFiles)
      .build { ctx =>
        val moduleId = ctx.module.id
        changes(moduleId, moduleRoot(ctx), ctx.depResults._1, config) match {
          case None =>
            val message = s"Header plugin is disabled for module $moduleId"
            ctx.log.info(message)
            message
          case Some(Seq()) =>
            s"All source files of module $moduleId have the header"
          case Some(missing) =>
            val files = missing.map(c => s"  ${c.file.relativeTo(ctx.projectRoot)}").mkString("\n")
            ctx.log.error(s"${missing.size} file(s) without the header:\n$files")
            throw RuntimeException(
              s"${missing.size} source file(s) of module $moduleId have a missing or outdated header; " +
                "run headerCreate to fix them"
            )
        }
      }

  def createTask(config: Header.HeaderPluginConfig, core: CoreTasks): PluginTask[String] =
    TaskBuilder[String]("headerCreate")
      .withSupportedModuleTypes(ModuleTypes)
      .withCategory("Header")
      .withDescription("Add or update the license header in source files")
      .dependsOn(core.sourceFiles)
      .build { ctx =>
        val moduleId = ctx.module.id
        changes(moduleId, moduleRoot(ctx), ctx.depResults._1, config) match {
          case None =>
            val message = s"Header plugin is disabled for module $moduleId"
            ctx.log.info(message)
            message
          case Some(updates) =>
            updates.foreach { c =>
              os.write.over(c.file, c.updated)
              ctx.log.info(s"Updated header of ${c.file.relativeTo(ctx.projectRoot)}")
            }
            s"Updated the header of ${updates.size} file(s) of module $moduleId"
        }
      }
}
