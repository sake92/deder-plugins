package ba.sake.deder.avro

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.{DederModule, ModuleType, ScalaModule}
import ba.sake.deder.plugins.Avro

private[avro] object AvroTasks {

  private val category = "Avro"

  /** The Avro library is only for the JVM, but the case classes of the `standard` format do not need it. */
  private val moduleTypes = Set(
    ModuleType.SCALA,
    ModuleType.SCALA_TEST,
    ModuleType.SCALA_JS,
    ModuleType.SCALA_JS_TEST,
    ModuleType.SCALA_NATIVE,
    ModuleType.SCALA_NATIVE_TEST
  )

  /** The Scala version this plugin, and so [[AvroWorker]], is compiled with: the worker's classpath needs its library.
    * Keep it equal to `scalaVersion` in the root deder.pkl (a test checks it).
    */
  val pluginScalaVersion = "3.9.0"

  def sourceFilesTask(config: Avro.AvroPluginConfig): PluginTask[Seq[os.Path]] =
    TaskBuilder
      .sourceFiles("avroSourceFiles")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Avro schemas, protocols and data files read by avroGenerate")
      .withCategory(category)
      .build { ctx =>
        val settings = settingsOrThrow(ctx.module, config)
        if !settings.enabled then Seq.empty
        else CodegenJob.collectFiles(inputDirs(ctx.projectRoot, ctx.module, settings))
      }

  /** Everything besides the Avro files that changes the generated code, so the cached generator runs again when it
    * changes.
    */
  def configTask(config: Avro.AvroPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("avroConfig")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("The avro plugin config of the module")
      .withCategory(category)
      .build { ctx =>
        // Deder only logs an error of a config task in watch mode, so an invalid config is a value too:
        // avroGenerate then runs, and fails with the error
        try s"${settingsOrThrow(ctx.module, config)} scalaVersion=${scalaVersion(ctx.module)}"
        catch case e: RuntimeException => s"invalid: ${e.getMessage}"
      }

  def sourceGeneratorTask(
      config: Avro.AvroPluginConfig,
      sourceFiles: TaskRef[Seq[os.Path]],
      codegenConfig: TaskRef[String]
  ): PluginTask[os.Path] =
    TaskBuilder
      .sourceGenerator("avroGenerate")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Generates Scala case classes from Avro schemas")
      .withCategory(category)
      .dependsOn(sourceFiles)
      .dependsOn(codegenConfig)
      .buildCached { ctx =>
        val (files, _) = ctx.depResults
        val settings = settingsOrThrow(ctx.module, config)
        val out = ctx.out / "sources"
        os.remove.all(out)
        os.makeDir.all(out)
        if !settings.enabled then ctx.log.debug("Avro codegen is disabled")
        else if files.isEmpty then
          ctx.log.debug(s"No Avro files in ${settings.inputDirs.mkString(", ")}, nothing to generate")
        else {
          val classpath = ctx.fetchDependencies(
            workerDependencies(settings.avrohuggerVersion).map(Dependency(_, scalaVersion(ctx.module)))
          ) :+ workerLocation
          val jobFile = ctx.out / "job.properties"
          val writer = java.io.FileWriter(jobFile.toIO, java.nio.charset.StandardCharsets.UTF_8)
          try CodegenJob(files, out, scalaVersion(ctx.module), settings).toProperties.store(writer, null)
          finally writer.close()
          val command = Seq(
            (os.Path(sys.props("java.home")) / "bin" / "java").toString,
            "-cp",
            classpath.map(_.toString).distinct.mkString(java.io.File.pathSeparator),
            "ba.sake.deder.avro.AvroWorker",
            jobFile.toString
          )
          ctx.log.debug(s"Running ${command.mkString(" ")}")
          val result = os
            .proc(command)
            .call(cwd = ctx.projectRoot, stdout = os.Pipe, stderr = os.Pipe, check = false, timeout = 600000)
          val stderr = result.err.text().trim
          stderr.linesIterator.foreach(ctx.log.debug)
          if result.exitCode != 0 then {
            val error = stderr.linesIterator
              .collectFirst {
                case line if line.startsWith(AvroWorker.ErrorPrefix) => line.stripPrefix(AvroWorker.ErrorPrefix)
              }
              .getOrElse(stderr.linesIterator.toSeq.lastOption.getOrElse(s"exit code ${result.exitCode}"))
            throw RuntimeException(s"Avro codegen failed: $error")
          }
          ctx.log.info(s"Avro generated ${os.walk(out).count(os.isFile)} files from ${files.size} Avro files")
        }
        out
      }

  /** avrohugger, and the Scala library the plugin is compiled with, which the worker needs. */
  def workerDependencies(avrohuggerVersion: String): Seq[String] =
    Seq(
      s"com.julianpeeters:avrohugger-core_3:$avrohuggerVersion",
      s"com.julianpeeters:avrohugger-filesorter_3:$avrohuggerVersion",
      s"org.scala-lang:scala-library:$pluginScalaVersion",
      s"org.scala-lang:scala3-library_3:$pluginScalaVersion"
    )

  /** The JAR (or classes directory) with [[AvroWorker]]: this plugin's own. */
  private def workerLocation: os.Path =
    os.Path(java.nio.file.Paths.get(AvroWorker.getClass.getProtectionDomain.getCodeSource.getLocation.toURI))

  private def settingsOrThrow(module: DederModule, config: Avro.AvroPluginConfig): AvroSettings =
    try AvroSettings.forModule(module, config)
    catch case e: IllegalArgumentException => throw RuntimeException(e.getMessage)

  private def scalaVersion(module: DederModule): String = module.asInstanceOf[ScalaModule].scalaVersion

  private def inputDirs(projectRoot: os.Path, module: DederModule, settings: AvroSettings): Seq[os.Path] = {
    val root =
      if module.root == "." || module.root.isEmpty then projectRoot else projectRoot / os.RelPath(module.root)
    settings.inputDirs.map(dir => os.Path(dir, root))
  }
}
