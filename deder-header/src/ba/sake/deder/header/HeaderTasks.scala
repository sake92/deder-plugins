package ba.sake.deder.header

import java.nio.ByteBuffer
import java.nio.charset.{CharacterCodingException, StandardCharsets}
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
      val contents = sourceFiles
        .filter(os.isFile)
        .filterNot(file => isExcluded(file, moduleRoot, excludes))
        .sortBy(_.toString)
        .map(file => file -> readUtf8(file))
      // Writing such a file back would replace its non-ASCII characters
      val notUtf8 = contents.collect { case (file, None) => file }
      if notUtf8.nonEmpty then
        throw RuntimeException(
          s"${notUtf8.size} source file(s) of module $moduleId are not UTF-8; convert them or add them to excludes:\n" +
            notUtf8.map(file => s"  $file").mkString("\n")
        )
      contents.collect { case (file, Some(content)) => editor.update(content).map(Change(file, _)) }.flatten
    }
  }

  /** The text of a file, or None when it is not valid UTF-8. */
  private def readUtf8(file: os.Path): Option[String] =
    try Some(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(os.read.bytes(file))).toString)
    catch { case _: CharacterCodingException => None }

  private def isExcluded(file: os.Path, moduleRoot: os.Path, excludes: Seq[PathMatcher]): Boolean =
    file.startsWith(moduleRoot) && {
      val relative = file.relativeTo(moduleRoot).toNIO
      excludes.exists(_.matches(relative))
    }

  private def moduleRoot(ctx: TaskContext[?]): os.Path =
    os.Path(ctx.module.root, ctx.projectRoot)

  /** `headerCheck` and `headerCreate` depend on this task, so they run again in watch mode when the config changes. A
    * hash, because the config can hold secrets and task results are printed and stored on disk.
    */
  def configTask(config: Header.HeaderPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("headerConfig")
      .withSupportedModuleTypes(ModuleTypes)
      .withDescription("Hash of the header plugin config of the module")
      .withCategory("Header")
      .build(ctx => summon[Hashable[String]].hash(HeaderConfigNormalizer.normalize(ctx.module.id, config).toString))

  def checkTask(config: Header.HeaderPluginConfig, configTask: TaskRef[String], core: CoreTasks): PluginTask[String] =
    TaskBuilder[String]("headerCheck")
      .withSupportedModuleTypes(ModuleTypes)
      .withCategory("Header")
      .withDescription("Check that every source file starts with the license header")
      .dependsOn(core.sourceFiles)
      .dependsOn(configTask)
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

  def createTask(config: Header.HeaderPluginConfig, configTask: TaskRef[String], core: CoreTasks): PluginTask[String] =
    TaskBuilder[String]("headerCreate")
      .withSupportedModuleTypes(ModuleTypes)
      .withCategory("Header")
      .withDescription("Add or update the license header in source files")
      .dependsOn(core.sourceFiles)
      .dependsOn(configTask)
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
