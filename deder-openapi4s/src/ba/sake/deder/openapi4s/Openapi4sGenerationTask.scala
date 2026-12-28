package ba.sake.deder.openapi4s

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.{DederModule, ModuleType, ScalaModule}
import ba.sake.deder.plugins.Openapi4s
import scala.jdk.CollectionConverters.*

private[openapi4s] object Openapi4sGenerationTask:
  private val mainClass = "ba.sake.openapi4s.cli.OpenApi4sMain"
  private val moduleTypes = Set(ModuleType.SCALA, ModuleType.SCALA_JS, ModuleType.SCALA_NATIVE)

  /** `openapi4sGenerate` depends on this task, so it runs again in watch mode when the config changes. A hash, because
    * the config can hold secrets and task results are printed and stored on disk.
    */
  def configTask(config: Openapi4s.Openapi4sPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("openapi4sConfig")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Hash of the openapi4s plugin config of the module")
      .withCategory("OpenAPI4s")
      .build { ctx =>
        // the module's settings the generator uses too
        val scalaVersion = ctx.module.asInstanceOf[ScalaModule].scalaVersion
        val module = Seq(defaultInput(ctx.module), defaultTarget(ctx.module), scalaVersion)
        summon[Hashable[String]].hash(s"${settingsFor(ctx.module.id, config)} module=$module")
      }

  def make(config: Openapi4s.Openapi4sPluginConfig, configTask: TaskRef[String]): PluginTask[String] =
    TaskBuilder[String]("openapi4sGenerate").withSupportedModuleTypes(moduleTypes).withCategory("OpenAPI4s")
      .dependsOn(configTask)
      .build { ctx =>
        val settings = settingsFor(ctx.module.id, config)
        val root = moduleRoot(ctx.projectRoot, ctx.module)
        val input = settings.input.getOrElse(defaultInput(ctx.module))
        val inputPath = Option.when(!isRemote(input))(resolve(root, input))
        skipReason(ctx.module.id, settings.enabled, settings.input.isDefined, inputPath.forall(os.exists)) match
          case Some(reason) =>
            ctx.log.info(reason)
            reason
          case None =>
            val target = resolve(root, settings.targetDir.getOrElse(defaultTarget(ctx.module)))
            require(settings.basePackage.nonEmpty, s"OpenAPI4s basePackage must be set for module ${ctx.module.id}")
            inputPath.foreach(p => require(os.exists(p), s"OpenAPI4s input does not exist: $p"))
            os.makeDir.all(target)

            val scalaVersion = ctx.module.asInstanceOf[ScalaModule].scalaVersion
            // The CLI runs in a separate JVM and its jars never enter the consumer compile classpath.
            val cliJars = ctx.fetchDependencies(
              Seq(Dependency(s"ba.sake:openapi4s-cli_2.13:${settings.version}", scalaVersion)))
            val args = Seq(
              "--models", settings.models,
              "--url", inputPath.fold(input)(_.toNIO.toUri.toString),
              "--baseFolder", target.toString,
              "--basePackage", settings.basePackage,
              "--validation", settings.validation
            ) ++ optional("--framework", settings.framework) ++
              optional("--client", settings.client) ++
              (if settings.tags.isEmpty then Seq.empty else Seq("--tags", settings.tags.mkString(","))) ++
              settings.extraArgs
            val command = Seq(
              sys.props.getOrElse("java.home", "") + "/bin/java",
              "-cp", cliJars.map(_.toString).mkString(java.io.File.pathSeparator), mainClass
            ) ++ args
            ctx.log.info(s"Generating OpenAPI4s sources in $target")
            val result = os.proc(command).call(cwd = root, stdout = os.Pipe, stderr = os.Pipe, check = false, timeout = 600000)
            val stdout = result.out.text().trim
            if stdout.nonEmpty then stdout.linesIterator.foreach(line => ctx.log.info(line))
            val stderr = result.err.text().trim
            if stderr.nonEmpty then stderr.linesIterator.foreach(line => ctx.log.warn(line))
            if result.exitCode != 0 then throw RuntimeException(s"OpenAPI4s exited with code ${result.exitCode}")
            s"Generated OpenAPI4s sources in $target"
      }

  /** Why generation does not run for a module, if it does not. Modules without the default spec file are skipped,
    * while an explicitly configured `input` that does not exist is an error.
    */
  def skipReason(moduleId: String, enabled: Boolean, explicitInput: Boolean, inputExists: Boolean): Option[String] =
    if !enabled then Some(s"OpenAPI4s generation is disabled for module $moduleId")
    else if !explicitInput && !inputExists then Some(s"OpenAPI4s skipped for module $moduleId: no OpenAPI spec found")
    else None

  /** An `input` starting with `http://` or `https://` is passed to the CLI as is, every other value is a local path. */
  def isRemote(input: String): Boolean =
    val lower = input.toLowerCase
    lower.startsWith("http://") || lower.startsWith("https://")

  private[openapi4s] case class Settings(
      enabled: Boolean,
      basePackage: String,
      models: String,
      framework: String,
      client: String,
      validation: String,
      tags: Seq[String],
      input: Option[String],
      targetDir: Option[String],
      version: String,
      extraArgs: Seq[String]
  )

  private[openapi4s] def settingsFor(moduleId: String, config: Openapi4s.Openapi4sPluginConfig): Settings =
    val defaults = config.defaults
    val overrideConfig = Option(config.modules.get(moduleId))
    def value(f: Openapi4s.ModuleOverride => String, default: String): String =
      overrideConfig.flatMap(v => Option(f(v))).orElse(Option(default)).getOrElse("").trim
    Settings(
      enabled = overrideConfig.flatMap(v => Option(v.enabled).map(_.booleanValue())).getOrElse(defaults.enabled),
      basePackage = value(_.basePackage, defaults.basePackage),
      models = value(_.models, defaults.models),
      framework = value(_.framework, defaults.framework),
      client = value(_.client, defaults.client),
      validation = value(_.validation, defaults.validation),
      tags = overrideConfig.flatMap(v => Option(v.tags)).getOrElse(defaults.tags).asScala.toSeq,
      input = Option(value(_.input, defaults.input)).filter(_.nonEmpty),
      targetDir = Option(value(_.targetDir, defaults.targetDir)).filter(_.nonEmpty),
      version = value(_.version, defaults.version),
      extraArgs = overrideConfig.flatMap(v => Option(v.extraArgs)).getOrElse(defaults.extraArgs).asScala.toSeq
    )

  private def optional(flag: String, value: String): Seq[String] =
    if value.isEmpty || value == "none" then Seq.empty else Seq(flag, value)

  private def moduleRoot(projectRoot: os.Path, module: DederModule): os.Path =
    if module.root == "." || module.root.isEmpty then projectRoot
    else projectRoot / os.RelPath(module.root)

  private def defaultInput(module: DederModule): String =
    val resources = module.asInstanceOf[ScalaModule].resources.asScala.headOption.getOrElse("resources")
    s"$resources/openapi.json"

  private def defaultTarget(module: DederModule): String =
    module.sources.asScala.headOption.getOrElse("src")

  private def resolve(root: os.Path, value: String): os.Path =
    os.Path(value, root)
