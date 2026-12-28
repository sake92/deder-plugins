package ba.sake.deder.squery

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.plugins.Squery

import java.io.File

object SqueryGenerationTask {
  private val supportedModuleTypes = Set(ModuleType.SCALA, ModuleType.SCALA_TEST)

  /** `squeryGenerate` depends on this task, so it runs again in watch mode when the config changes. A hash, because
    * the config can hold secrets and task results are printed and stored on disk.
    */
  def configTask(config: Squery.SqueryPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("squeryConfig")
      .withSupportedModuleTypes(supportedModuleTypes)
      .withDescription("Hash of the squery plugin config of the module")
      .withCategory("Squery")
      .build(ctx => summon[Hashable[String]].hash(SqueryConfigNormalizer.normalize(ctx.module.id, config).toString))

  def make(config: Squery.SqueryPluginConfig, configTask: TaskRef[String]): PluginTask[os.Path] =
    TaskBuilder.sourceGenerator("squeryGenerate").withSupportedModuleTypes(supportedModuleTypes).withCategory("Squery")
      .dependsOn(configTask)
      .build { ctx =>
        val sourceOut = ctx.out / "sources"
        val resolved = SqueryConfigNormalizer.normalize(ctx.module.id, config)
        os.remove.all(sourceOut) // it can have classes with other names, of a previous config
        os.makeDir.all(sourceOut)

        if shouldGenerate(resolved) then {
          require(resolved.schemaMappings.nonEmpty, s"Squery schemaMappings are required for module '${ctx.module.id}'")

          val cli = Dependency(s"ba.sake:squery-cli_2.13:${resolved.squeryVersion}", "2.13.16")
          val jdbcDeps = resolved.jdbcDeps.map(Dependency(_, "2.13.16"))
          val classpath = ctx.fetchDependencies(FetchRequest(cli +: jdbcDeps))
          ctx.log.info(s"Generating Squery sources for ${ctx.module.id}")
          run(classpath, arguments(resolved, sourceOut), ctx.out, ctx.projectRoot, ctx.log.info)
        }

        sourceOut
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

  /** Runs the CLI in its own JVM: it exits the JVM when it fails, and JDBC drivers are looked up only once per JVM, so
    * in the Deder server a second run would not find the driver.
    */
  private def run(classpath: Seq[os.Path], args: Seq[String], out: os.Path, cwd: os.Path, log: String => Unit): Unit = {
    val java = os.Path(System.getProperty("java.home")) / "bin" / "java"
    val command = Seq("-cp", classpath.mkString(File.pathSeparator), "ba.sake.squery.cli.SqueryMain") ++ args
    // In a file only its owner can read: the JDBC url can have a password, and everyone can see a process's arguments
    val argsFile = os.temp(command.map(quoteArg).mkString("\n"), dir = out, prefix = "squery-args")
    try {
      val result = os
        .proc(java, s"@$argsFile")
        .call(cwd = cwd, stdout = os.ProcessOutput.Readlines(log), mergeErrIntoOut = true, check = false)
      if result.exitCode != 0 then
        throw RuntimeException(s"Squery failed with exit code ${result.exitCode}, see its output above")
    } finally os.remove(argsFile)
  }

  /** Quotes an argument for a `java @argfile`. */
  private[squery] def quoteArg(arg: String): String =
    "\"" + arg.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
