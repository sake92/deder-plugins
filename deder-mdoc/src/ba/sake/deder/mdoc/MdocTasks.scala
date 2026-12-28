package ba.sake.deder.mdoc

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.{DederModule, ModuleType, ScalaModule}
import ba.sake.deder.plugins.Mdoc

private[mdoc] object MdocTasks {

  def all(config: Mdoc.MdocPluginConfig, core: CoreTasks): Seq[PluginTask[?]] = {
    def enabled(module: DederModule): Boolean = MdocConfigNormalizer.normalize(module.id, config).enabled
    val supported = Set(ModuleType.SCALA)

    val sourceFiles = TaskBuilder
      .sourceFiles("mdocSourceFiles")
      .withDescription("Files mdoc reads from the input directory")
      .withCategory("mdoc")
      .withSupportedModuleTypes(supported)
      .withEnabled(enabled)
      .build { ctx =>
        val input = MdocRunner.inputPath(ctx.projectRoot, MdocConfigNormalizer.normalize(ctx.module.id, config))
        if os.isDir(input) then os.walk(input).filter(os.isFile(_)).sorted
        else if os.isFile(input) then Seq(input)
        else Seq.empty
      }

    // The mdoc tasks depend on it, so they run again in watch mode when the config changes. A hash, because the config
    // can hold secrets and task results are printed and stored on disk.
    val configTask = TaskBuilder
      .configValue[String]("mdocConfig")
      .withDescription("Hash of the mdoc plugin config of the module")
      .withCategory("mdoc")
      .withSupportedModuleTypes(supported)
      .withEnabled(enabled)
      .build(ctx => summon[Hashable[String]].hash(MdocConfigNormalizer.normalize(ctx.module.id, config).toString))

    def mdocTask(name: String, check: Boolean, description: String) =
      TaskBuilder[os.Path](name)
        .withDescription(description)
        .withCategory("mdoc")
        .withSupportedModuleTypes(supported)
        .withEnabled(enabled)
        .dependsOn(sourceFiles)
        .dependsOn(core.compile)
        .dependsOn(core.runClasspath)
        .dependsOn(core.scalaVersion)
        .dependsOn(core.javaHome)
        .dependsOn(configTask)
        .build { ctx =>
          val (_, compiled, runClasspath, scalaVersion, javaHome, _) = ctx.depResults
          val settings = MdocConfigNormalizer.normalize(ctx.module.id, config)
          val input = MdocRunner.inputPath(ctx.projectRoot, settings)
          if !os.exists(input) then throw RuntimeException(s"mdoc input $input does not exist")
          val output = MdocRunner.outputPath(ctx.projectRoot, settings) match {
            case Some(path) => path
            case None if check =>
              throw RuntimeException(
                s"$name compares mdoc's output with the files in `output`: set `output` for module ${ctx.module.id}"
              )
            case None => ctx.out / "site" / (if os.isDir(input) then Seq.empty else Seq(input.last))
          }
          // mdoc's --check passes when the output does not exist yet
          if check && !os.exists(output) then
            throw RuntimeException(s"mdoc output $output does not exist: run `deder exec -t mdoc -m ${ctx.module.id}`")
          val mdocClasspath =
            ctx.fetchDependencies(FetchRequest(MdocRunner.mdocDependencies(settings.mdocVersion, scalaVersion)))
          val moduleScalacOptions = ctx.module match {
            case m: ScalaModule => m.scalacOptions.asScala.toSeq
            case _              => Seq.empty
          }
          val command = MdocRunner.command(
            javaCmd = javaHome.map(home => (home / "bin" / "java").toString).getOrElse("java"),
            settings = settings,
            mdocClasspath = mdocClasspath,
            classpath = (compiled.classesDir +: runClasspath).distinct,
            scalacOptions = moduleScalacOptions ++ settings.scalacOptions,
            input = input,
            output = output,
            cleanTarget = !check && os.isDir(input) && output.startsWith(ctx.out),
            check = check
          )
          ctx.log.debug(command.mkString(" "))
          val result = os
            .proc(command)
            .call(
              cwd = ctx.projectRoot,
              stdout = os.ProcessOutput.Readlines(line => ctx.output(line + "\n")),
              mergeErrIntoOut = true,
              check = false
            )
          if result.exitCode != 0 then
            throw RuntimeException(
              if check then
                s"mdoc output in $output is not up to date, or a code fence failed: see above, " +
                  s"then run `deder exec -t mdoc -m ${ctx.module.id}`"
              else s"mdoc failed with exit code ${result.exitCode}"
            )
          output
        }

    Seq(
      sourceFiles,
      configTask,
      mdocTask("mdoc", check = false, "Compiles and runs the Scala code fences in the Markdown and writes the result"),
      mdocTask("mdocCheck", check = true, "Fails when the files in `output` differ from what mdoc would write")
    )
  }
}

private[mdoc] object MdocRunner {

  /** Paths are relative to the project root, like `docs` and `README.md` usually are. */
  def inputPath(projectRoot: os.Path, settings: ResolvedMdocConfig): os.Path =
    os.Path(settings.input, projectRoot)

  def outputPath(projectRoot: os.Path, settings: ResolvedMdocConfig): Option[os.Path] =
    settings.output.map(os.Path(_, projectRoot))

  /** mdoc, with its Scala compiler raised to the module's Scala version, so the code fences compile like the module. */
  def mdocDependencies(mdocVersion: String, scalaVersion: String): Seq[Dependency] = {
    val compiler =
      if scalaVersion.startsWith("3.") then Seq(s"org.scala-lang:scala3-compiler_3:$scalaVersion")
      else Seq(s"org.scala-lang:scala-compiler:$scalaVersion", s"org.scala-lang:scala-reflect:$scalaVersion")
    (s"org.scalameta::mdoc:$mdocVersion" +: compiler).map(Dependency(_, scalaVersion))
  }

  def command(
      javaCmd: String,
      settings: ResolvedMdocConfig,
      mdocClasspath: Seq[os.Path],
      classpath: Seq[os.Path],
      scalacOptions: Seq[String],
      input: os.Path,
      output: os.Path,
      cleanTarget: Boolean,
      check: Boolean
  ): Seq[String] = {
    def cp(paths: Seq[os.Path]) = paths.map(_.toString).mkString(java.io.File.pathSeparator)
    Seq(javaCmd) ++ settings.jvmOptions ++ Seq("-cp", cp(mdocClasspath), "mdoc.Main") ++
      Seq("--in", input.toString, "--out", output.toString, "--classpath", cp(classpath)) ++
      Option.when(scalacOptions.nonEmpty)(Seq("--scalac-options", scalacOptions.mkString(" "))).toSeq.flatten ++
      settings.variables.toSeq.sorted.flatMap((name, value) => Seq(s"--site.$name", value)) ++
      Option.when(cleanTarget)("--clean-target") ++
      Option.when(check)("--check") ++
      settings.extraArgs
  }
}
