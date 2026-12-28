package ba.sake.deder.caliban

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.{DederModule, ModuleType, ScalaModule}
import ba.sake.deder.plugins.Caliban

private[caliban] object CalibanTasks {

  private val category = "Caliban"

  private val moduleTypes = Set(ModuleType.SCALA, ModuleType.SCALA_TEST, ModuleType.SCALA_JS, ModuleType.SCALA_JS_TEST)

  private val calibanOrg = "com.github.ghostdogpr"

  /** The Scala version this plugin, and so [[CalibanWorker]], is compiled with: the worker's classpath needs its
    * library. Keep it equal to `scalaVersion` in the root deder.pkl (a test checks it).
    */
  val pluginScalaVersion = "3.9.0"

  def sourceFilesTask(config: Caliban.CalibanPluginConfig): PluginTask[Seq[os.Path]] =
    TaskBuilder
      .sourceFiles("calibanSourceFiles")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("GraphQL schemas (.graphql) read by calibanGenerate")
      .withCategory(category)
      .build { ctx =>
        val settings = settingsOrThrow(ctx.module, config)
        if !settings.enabled then Seq.empty else schemaFiles(ctx.projectRoot, ctx.module, settings).map(_._1)
      }

  /** Everything besides the schema files that changes the generated code, so the cached generator runs again when it
    * changes. A hash, because `headers` can hold secrets and task results are printed and stored on disk.
    */
  def configTask(config: Caliban.CalibanPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("calibanConfig")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Hash of the caliban plugin config of the module")
      .withCategory(category)
      .build { ctx =>
        val scalafmtConf = ctx.projectRoot / ".scalafmt.conf"
        val scalafmt = if os.isFile(scalafmtConf) then os.read(scalafmtConf).hashCode else 0
        // Deder only logs an error of a config task in watch mode, so an invalid config is a value too:
        // calibanGenerate then runs, and fails with the error
        try configHash(settingsOrThrow(ctx.module, config), scalafmt)
        catch case e: RuntimeException => s"invalid: ${e.getMessage}"
      }

  private[caliban] def configHash(settings: CalibanSettings, scalafmtHash: Int): String =
    summon[Hashable[String]].hash(s"$settings scalafmt=$scalafmtHash")

  def sourceGeneratorTask(
      config: Caliban.CalibanPluginConfig,
      sourceFiles: TaskRef[Seq[os.Path]],
      codegenConfig: TaskRef[String],
      allDependencies: TaskRef[Seq[Dependency]]
  ): PluginTask[os.Path] =
    TaskBuilder
      .sourceGenerator("calibanGenerate")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Generates Caliban clients and schema types from GraphQL schemas")
      .withCategory(category)
      .dependsOn(sourceFiles)
      .dependsOn(codegenConfig)
      .dependsOn(allDependencies)
      .buildCached { ctx =>
        val (_, _, dependencies) = ctx.depResults
        val settings = settingsOrThrow(ctx.module, config)
        val out = ctx.out / "sources"
        os.remove.all(out)
        os.makeDir.all(out)
        val root = moduleRoot(ctx.projectRoot, ctx.module)
        val jobs =
          if settings.enabled then
            CodegenJob.plan(settings, root, schemaFiles(ctx.projectRoot, ctx.module, settings), out)
          else Seq.empty
        if !settings.enabled then ctx.log.debug("Caliban codegen is disabled")
        else if jobs.isEmpty then
          ctx.log.debug(s"No GraphQL schemas in ${settings.inputDirs.mkString(", ")}, nothing to generate")
        else {
          checkCalibanDependency(dependencies, jobs, settings.calibanVersion).foreach(ctx.log.warn)
          val scalaVersion = ctx.module.asInstanceOf[ScalaModule].scalaVersion
          val classpath = ctx.fetchDependencies(
            workerDependencies(settings.calibanVersion).map(Dependency(_, scalaVersion))
          ) :+ workerLocation
          // They hold the schemas' headers, which can be secrets: deleted after the run
          val jobsDir = ctx.out / "jobs"
          os.remove.all(jobsDir)
          os.makeDir.all(jobsDir)
          val jobFiles = jobs.zipWithIndex.map { (job, i) =>
            if !job.codegen.splitFiles then os.makeDir.all(job.toPath / os.up)
            val file = jobsDir / s"job-$i.properties"
            val writer = java.io.FileWriter(file.toIO, java.nio.charset.StandardCharsets.UTF_8)
            try job.toProperties(ctx.projectRoot).store(writer, job.schemaPath)
            finally writer.close()
            file
          }
          val command = Seq(
            os.Path(sys.props("java.home")).toString + "/bin/java",
            "-cp",
            classpath.map(_.toString).distinct.mkString(java.io.File.pathSeparator),
            "ba.sake.deder.caliban.CalibanWorker"
          ) ++ jobFiles.map(_.toString)
          ctx.log.debug(s"Running ${command.mkString(" ")}")
          // The project root as working directory: Caliban reads .scalafmt.conf from there, like under sbt
          val result =
            try
              os.proc(command)
                .call(cwd = ctx.projectRoot, stdout = os.Pipe, stderr = os.Pipe, check = false, timeout = 600000)
            finally os.remove.all(jobsDir)
          val stderr = result.err.text().trim
          if result.exitCode != 0 then {
            stderr.linesIterator.foreach(ctx.log.debug)
            val error = stderr.linesIterator
              .collectFirst {
                case line if line.startsWith(CalibanWorker.ErrorPrefix) => line.stripPrefix(CalibanWorker.ErrorPrefix)
              }
              .getOrElse(stderr.linesIterator.toSeq.lastOption.getOrElse(s"exit code ${result.exitCode}"))
            throw RuntimeException(s"Caliban codegen failed: $error")
          }
          stderr.linesIterator.foreach(ctx.log.debug)
          val generated = if os.exists(out) then os.walk(out).count(_.ext == "scala") else 0
          ctx.log.info(s"Caliban generated $generated files from ${jobs.size} schemas")
        }
        out
      }

  /** caliban-codegen, and the Scala library the plugin is compiled with, which the worker needs. */
  def workerDependencies(calibanVersion: String): Seq[String] =
    Seq(
      s"com.github.ghostdogpr:caliban-codegen_3:$calibanVersion",
      s"org.scala-lang:scala-library:$pluginScalaVersion",
      s"org.scala-lang:scala3-library_3:$pluginScalaVersion"
    )

  /** The JAR (or classes directory) with [[CalibanWorker]]: this plugin's own. */
  private def workerLocation: os.Path =
    os.Path(java.nio.file.Paths.get(CalibanWorker.getClass.getProtectionDomain.getCodeSource.getLocation.toURI))

  /** A warning when the module cannot compile the generated code: clients need caliban-client, schemas caliban. */
  def checkCalibanDependency(
      dependencies: Seq[Dependency],
      jobs: Seq[CodegenJob],
      calibanVersion: String
  ): Seq[String] = {
    val artifacts = dependencies.flatMap { d =>
      d.declaration.split(',').head.trim.split(':').filter(_.nonEmpty).toList match {
        case `calibanOrg` :: artifact :: version :: _ => Some(artifact -> version)
        case _                                        => None
      }
    }
    def has(name: String) = artifacts.exists(_._1.startsWith(name))
    val needsClient = jobs.exists(_.codegen.genType == "client")
    val needsServer = jobs.exists(_.codegen.genType == "schema")
    val missingClient = Option.when(needsClient && !has("caliban-client"))(
      s"""The generated client needs caliban-client, e.g. "$calibanOrg::caliban-client:$calibanVersion""""
    )
    val missingServer = Option.when(
      needsServer && !artifacts.exists(a =>
        a._1 == "caliban" || a._1.startsWith("caliban-") && !a._1.startsWith("caliban-client")
      )
    )(
      s"""The generated schema types need caliban, e.g. "$calibanOrg::caliban:$calibanVersion""""
    )
    val versions = artifacts.map(_._2).distinct.filter(_ != calibanVersion)
    val otherVersion = Option.when(versions.nonEmpty)(
      s"Caliban codegen version $calibanVersion differs from the Caliban libraries' ${versions.mkString(", ")}: set calibanVersion to match"
    )
    missingClient.toSeq ++ missingServer ++ otherVersion
  }

  private def settingsOrThrow(module: DederModule, config: Caliban.CalibanPluginConfig): CalibanSettings =
    try CalibanSettings.forModule(module, config)
    catch case e: IllegalArgumentException => throw RuntimeException(e.getMessage)

  /** The `.graphql` files in the input directories and the files of `schemas` entries, each with its directory. */
  private def schemaFiles(
      projectRoot: os.Path,
      module: DederModule,
      settings: CalibanSettings
  ): Seq[(os.Path, os.Path)] = {
    val root = moduleRoot(projectRoot, module)
    val inInputDirs = settings.inputDirs.map(dir => os.Path(dir, root)).filter(os.isDir).flatMap { dir =>
      os.walk(dir, skip = _.last.startsWith(".")).filter(p => os.isFile(p) && p.ext == "graphql").sorted.map(_ -> dir)
    }
    (inInputDirs ++ configuredFiles(settings, root, module.id).map(file => file -> file / os.up)).distinctBy(_._1)
  }

  /** The files of `schemas` entries, which can be outside of the input directories. */
  private[caliban] def configuredFiles(settings: CalibanSettings, root: os.Path, moduleId: String): Seq[os.Path] =
    settings.schemas.flatMap(_.file).distinct.map { file =>
      val path = os.Path(file, root)
      if !os.isFile(path) then
        throw RuntimeException(s"Caliban schema file '$file' of module $moduleId does not exist: $path")
      path
    }

  private def moduleRoot(projectRoot: os.Path, module: DederModule): os.Path =
    if module.root == "." || module.root.isEmpty then projectRoot else projectRoot / os.RelPath(module.root)
}
