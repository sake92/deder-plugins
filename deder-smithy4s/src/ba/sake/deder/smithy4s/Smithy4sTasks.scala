package ba.sake.deder.smithy4s

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.{DederModule, ModuleType, ScalaModule}
import ba.sake.deder.plugins.Smithy4s
import scala.jdk.CollectionConverters.*

private[smithy4s] object Smithy4sTasks {

  private val category = "Smithy4s"

  private val moduleTypes = Set(
    ModuleType.SCALA,
    ModuleType.SCALA_TEST,
    ModuleType.SCALA_JS,
    ModuleType.SCALA_JS_TEST,
    ModuleType.SCALA_NATIVE,
    ModuleType.SCALA_NATIVE_TEST
  )

  private val smithy4sOrg = "com.disneystreaming.smithy4s"

  def sourceFilesTask(config: Smithy4s.Smithy4sPluginConfig): PluginTask[Seq[os.Path]] =
    TaskBuilder
      .sourceFiles("smithy4sSourceFiles")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Smithy models (.smithy and .json) and the smithy-build.json file read by smithy4sGenerate")
      .withCategory(category)
      .build { ctx =>
        val settings = Smithy4sSettings.forModule(ctx.module, config)
        if !settings.enabled then Seq.empty
        else {
          val root = moduleRoot(ctx.projectRoot, ctx.module)
          val models = settings.inputDirs.map(dir => os.Path(dir, root)).filter(os.isDir).flatMap { dir =>
            os.walk(dir).filter(p => os.isFile(p) && isModelFile(p))
          }
          (models ++ settings.smithyBuild.map(os.Path(_, root)).filter(os.isFile)).distinct.sorted
        }
      }

  /** Everything besides the models and the dependencies that changes the generated code, so the cached generator runs
    * again when it changes. A String: derived JSON codecs in plugins need Deder 0.26.0 or newer.
    */
  def configTask(config: Smithy4s.Smithy4sPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("smithy4sConfig")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("The smithy4s plugin config of the module")
      .withCategory(category)
      .build { ctx =>
        s"${Smithy4sSettings.forModule(ctx.module, config)} wildcard=${wildcardArgument(ctx.module)}"
      }

  def sourceGeneratorTask(
      config: Smithy4s.Smithy4sPluginConfig,
      sourceFiles: TaskRef[Seq[os.Path]],
      codegenConfig: TaskRef[String],
      allDependencies: TaskRef[Seq[Dependency]]
  ): PluginTask[os.Path] =
    TaskBuilder
      .sourceGenerator("smithy4sGenerate")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Generates Scala code, OpenAPI specs and Smithy library resources from Smithy models")
      .withCategory(category)
      .dependsOn(sourceFiles)
      .dependsOn(codegenConfig)
      .dependsOn(allDependencies)
      .buildCached { ctx =>
        val (files, _, dependencies) = ctx.depResults
        val settings = Smithy4sSettings.forModule(ctx.module, config)
        val sourceOut = ctx.out / "sources"
        val resourceOut = ctx.out / "resources"
        prepareDirectory(sourceOut)
        prepareDirectory(resourceOut)
        val root = moduleRoot(ctx.projectRoot, ctx.module)
        val inputDirs = settings.inputDirs.map(dir => os.Path(dir, root)).filter(os.isDir)
        if !settings.enabled then ctx.log.debug("Smithy4s codegen is disabled")
        else if !files.exists(isModelFile) then
          ctx.log.debug(s"No Smithy models in ${settings.inputDirs.mkString(", ")}, nothing to generate")
        else {
          val scalaVersion = ctx.module.asInstanceOf[ScalaModule].scalaVersion
          checkSmithy4sDependency(dependencies, settings.smithy4sVersion).foreach(ctx.log.warn)
          val metadataFile = ctx.out / "metadata" / "generated-metadata.smithy"
          os.write.over(
            metadataFile,
            Smithy4sCodegen.wildcardMetadata(wildcardArgument(ctx.module)),
            createFolders = true
          )
          // Specs in the module's dependencies (and in smithyDeps) are visible to codegen, but only the namespaces of
          // this module's models are generated: Smithy4s skips the namespaces that upstream jars already generated.
          val localJars = ctx
            .fetchDependencies(FetchRequest(dependencies ++ settings.smithyDeps.map(Dependency(_, scalaVersion))))
            .filter(_.ext == "jar")
            .distinct
          val cliClasspath =
            ctx.fetchDependencies(FetchRequest(
              Seq(Dependency(Smithy4sCodegen.cliDependency(settings.smithy4sVersion), scalaVersion))
            ))
          val args = Smithy4sCodegen.generateArgs(
            settings = settings,
            inputs = metadataFile +: inputDirs,
            sourceOut = sourceOut,
            resourceOut = resourceOut,
            localJars = localJars,
            smithyBuild = settings.smithyBuild.map(os.Path(_, root))
          )
          val command = Seq(
            os.Path(sys.props("java.home")).toString + "/bin/java",
            "-cp",
            cliClasspath.map(_.toString).mkString(java.io.File.pathSeparator),
            Smithy4sCodegen.mainClass
          ) ++ args
          ctx.log.debug(s"Running ${command.mkString(" ")}")
          val result =
            os.proc(command).call(cwd = root, stdout = os.Pipe, stderr = os.Pipe, check = false, timeout = 600000)
          val stderr = result.err.text().trim
          if result.exitCode != 0 then {
            stderr.linesIterator.foreach(ctx.log.error)
            throw RuntimeException(s"Smithy4s codegen exited with code ${result.exitCode}")
          }
          stderr.linesIterator.foreach(ctx.log.debug)
          val generated = result.out.lines().count(_.trim.nonEmpty)
          ctx.log.info(s"Smithy4s generated $generated files")
        }
        sourceOut
      }

  /** Depends on the models too: a change, e.g. of a comment, can give the same Scala code and other resources. */
  def resourceGeneratorTask(
      sourceFiles: TaskRef[Seq[os.Path]],
      sourceGenerator: TaskRef[os.Path],
      codegenConfig: TaskRef[String]
  ): PluginTask[os.Path] =
    TaskBuilder
      .resourceGenerator("smithy4sGenerateResources")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("OpenAPI specs and Smithy library resources generated by smithy4sGenerate")
      .withCategory(category)
      .dependsOn(sourceFiles)
      .dependsOn(sourceGenerator)
      .dependsOn(codegenConfig)
      .buildCached { ctx =>
        val (_, sourceOut, _) = ctx.depResults
        val resourceOut = ctx.out / "resources"
        prepareDirectory(resourceOut)
        val generated = sourceOut / os.up / "resources"
        if os.exists(generated) then os.copy.over(generated, resourceOut, createFolders = true)
        resourceOut
      }

  /** A warning when the module cannot compile the generated code, or compiles it against another Smithy4s version. */
  def checkSmithy4sDependency(dependencies: Seq[Dependency], smithy4sVersion: String): Option[String] = {
    val versions = dependencies
      .map(_.declaration.split(',').head.trim)
      .collect {
        case declaration if declaration.startsWith(s"$smithy4sOrg:") => declaration.split(':').last
      }
      .distinct
    if versions.isEmpty then
      Some(
        s"""The module has no Smithy4s dependency, the generated code needs one, e.g. "$smithy4sOrg::smithy4s-core:$smithy4sVersion""""
      )
    else
      Option.when(versions.exists(_ != smithy4sVersion))(
        s"Smithy4s codegen version $smithy4sVersion differs from the Smithy4s libraries' ${versions.mkString(", ")}: set smithy4sVersion to match"
      )
  }

  private def wildcardArgument(module: DederModule): String = {
    val scalaModule = module.asInstanceOf[ScalaModule]
    Smithy4sCodegen.wildcardArgument(scalaModule.scalaVersion, scalaModule.scalacOptions.asScala.toSeq)
  }

  private def isModelFile(path: os.Path): Boolean =
    path.ext == "smithy" || (path.ext == "json" && path.last != "smithy-build.json")

  private def moduleRoot(projectRoot: os.Path, module: DederModule): os.Path =
    if module.root == "." || module.root.isEmpty then projectRoot else projectRoot / os.RelPath(module.root)

  private def prepareDirectory(path: os.Path): Unit = {
    os.remove.all(path)
    os.makeDir.all(path)
  }
}
