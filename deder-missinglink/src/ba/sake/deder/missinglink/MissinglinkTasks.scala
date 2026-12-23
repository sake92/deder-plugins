package ba.sake.deder.missinglink

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.plugins.Missinglink

object MissinglinkTasks {

  // JVM modules only: Scala.js and Scala Native don't link against JVM bytecode at runtime
  private val supportedModuleTypes: Set[ModuleType] =
    Set(ModuleType.JAVA, ModuleType.JAVA_TEST, ModuleType.SCALA, ModuleType.SCALA_TEST)

  def checkTask(config: Missinglink.MissinglinkPluginConfig, core: CoreTasks): PluginTask[String] =
    TaskBuilder[String]("missinglinkCheck").withSupportedModuleTypes(supportedModuleTypes).withCategory("missinglink")
      .withDescription("Find calls to classes and methods missing from the runtime classpath with missinglink")
      .dependsOn(core.compile)
      .dependsOn(core.runClasspath)
      .build { ctx =>
        val (classes, classpath) = ctx.depResults
        val moduleId = ctx.module.id
        val resolved = MissinglinkConfigNormalizer.normalize(moduleId, config)
        if !resolved.enabled then {
          val msg = s"missinglink is disabled for module $moduleId"
          ctx.log.info(msg)
          msg
        } else {
          val result = MissinglinkChecker.check(classes, classpath, resolved, msg => ctx.log.debug(msg))
          result.filterNotes.foreach(n => ctx.log.info(n))
          val count = result.conflicts.size
          if count == 0 then {
            val msg = s"missinglink: no conflicts found in $moduleId"
            ctx.log.info(msg)
            msg
          } else {
            val before =
              if result.totalBeforeFilters != count then s" (${result.totalBeforeFilters} before filters)" else ""
            val summary = s"missinglink: $count conflict(s) found in $moduleId$before"
            ctx.log.error(summary + "\n" + MissinglinkChecker.format(result.conflicts))
            if resolved.failOnConflicts then throw new RuntimeException(s"$summary, see the log above")
            summary
          }
        }
      }
}
