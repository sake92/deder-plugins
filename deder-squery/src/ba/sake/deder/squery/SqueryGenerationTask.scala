package ba.sake.deder.squery

import ba.sake.deder.{*, given}
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.deps.Dependency
import ba.sake.deder.plugins.Squery

import java.lang.reflect.InvocationTargetException
import java.net.URLClassLoader

object SqueryGenerationTask {
  private val supportedModuleTypes = Set(ModuleType.SCALA, ModuleType.SCALA_TEST)

  def make(config: Squery.SqueryPluginConfig): AbstractTask[DederPath] =
    TaskBuilder
      .make[DederPath](
        name = "squeryGenerate",
        supportedModuleTypes = supportedModuleTypes,
        category = "Squery",
        kind = TaskKind.SourceGenerator
      )
      .build { ctx =>
        val sourceOut = ctx.out / "sources"
        val resolved = SqueryConfigNormalizer.normalize(ctx.module.id, config)
        os.makeDir.all(sourceOut)

        if shouldGenerate(resolved) then {
          require(resolved.schemaMappings.nonEmpty, s"Squery schemaMappings are required for module '${ctx.module.id}'")

          val cli = Dependency.make(s"ba.sake:squery-cli_2.13:${resolved.squeryVersion}", "2.13.16")
          val jdbcDeps = resolved.jdbcDeps.map(Dependency.make(_, "2.13.16"))
          val classpath = ctx.dependencyResolver.fetchFiles(cli +: jdbcDeps, Some(ctx.notifications))
          ctx.notifications.add(ServerNotification.logInfo(s"Generating Squery sources for ${ctx.module.id}"))
          run(classpath, arguments(resolved, sourceOut))
        }

        DederPath(sourceOut)
      }

  /** Squery generates sources only for modules with a database url, so adding the plugin leaves other modules alone. */
  def shouldGenerate(config: SqueryConfig): Boolean =
    config.enabled && config.jdbcUrl.nonEmpty

  def arguments(config: SqueryConfig, sourceOut: os.Path): Seq[String] = {
    def repeated(name: String, values: Seq[String]): Seq[String] =
      values.flatMap(value => Seq(name, value))

    val newtypesArgs =
      if config.squeryVersion == "0.12.0" then {
        require(config.newtypes == "none", "Squery 0.12.0 does not support newtypes")
        Seq.empty
      } else Seq("--newtypes", config.newtypes)

    Seq(
      "--jdbc-url", config.jdbcUrl,
      "--base-folder", sourceOut.toString,
      "--col-name-identifier-mapper", config.colNameIdentifierMapper,
      "--type-name-mapper", config.typeNameMapper,
      "--row-type-suffix", config.rowTypeSuffix,
      "--dao-type-suffix", config.daoTypeSuffix
    ) ++
      newtypesArgs ++
      repeated("--schema-mappings", config.schemaMappings.map { case (schema, pkg) => s"$schema:$pkg" }) ++
      repeated("--typeMappingRule", config.typeMappingRules) ++
      repeated("--includeTables", if config.includeTables.isEmpty then Seq(".*") else config.includeTables) ++
      repeated("--excludeTables", config.excludeTables)
  }

  private def run(classpath: Seq[os.Path], args: Seq[String]): Unit = {
    val thread = Thread.currentThread()
    val previousLoader = thread.getContextClassLoader
    val loader = new URLClassLoader(classpath.map(_.toNIO.toUri.toURL).toArray, ClassLoader.getPlatformClassLoader)
    try {
      thread.setContextClassLoader(loader)
      try loader.loadClass("ba.sake.squery.cli.SqueryMain").getMethod("main", classOf[Array[String]])
          .invoke(null, args.toArray)
      catch {
        case error: InvocationTargetException => throw error.getCause
      }
    } finally {
      thread.setContextClassLoader(previousLoader)
      loader.close()
    }
  }
}
