package ba.sake.deder.protobuf.protoc

import ba.sake.deder.plugin.{Dependency, FetchRequest, TaskContext}
import ba.sake.deder.config.DederProject.{DederModule, ScalaModule}
import ba.sake.deder.protobuf.config.ResolverSpec
import scala.util.Try

private[protoc] object ExecutableResolverSupport {

  def resolveExecutable[Deps <: Tuple](
      ctx: TaskContext[Deps],
      spec: ResolverSpec,
      moduleRoot: os.Path,
      workspace: os.Path,
      defaultCommand: String
  ): ResolvedExecutable =
    spec.kind match {
      case "system-path" =>
        ResolvedExecutable.command(spec.command)
      case "path" =>
        ResolvedExecutable.command(resolveProjectPath(moduleRoot, spec.path.getOrElse(
          throw IllegalArgumentException(s"Resolver kind 'path' requires a path for $defaultCommand")
        )).toString)
      case "binary-maven" =>
        val classifier = PlatformClassifier.current()
        val dependency = spec.dependency.getOrElse(
          throw IllegalArgumentException(s"Resolver kind 'binary-maven' requires a dependency for $defaultCommand")
        )
        val declaration = binaryDeclaration(dependency, classifier)
        val fetched = ctx
          .fetchDependencies(FetchRequest(Seq(Dependency(declaration, scalaVersion(ctx.module)))))
          .find(_.last.endsWith(s".${classifier.binaryExtension}"))
          .getOrElse(throw IllegalStateException(s"Failed to fetch binary artifact $declaration"))
        val executable = materializeExecutable(fetched, spec.executableSubpath, workspace / defaultCommand)
        ensureExecutable(executable)
        ResolvedExecutable.command(executable.toString)
      case "jvm-maven" =>
        val dependency = spec.dependency.getOrElse(
          throw IllegalArgumentException(s"Resolver kind 'jvm-maven' requires a dependency for $defaultCommand")
        )
        val mainClass = spec.mainClass.getOrElse(
          throw IllegalArgumentException(s"Resolver kind 'jvm-maven' requires a mainClass for $defaultCommand")
        )
        val jars = ctx.fetchDependencies(FetchRequest(Seq(Dependency(dependency, scalaVersion(ctx.module)))))
        val wrapper = createJvmWrapper(
          workspace = workspace,
          wrapperName = defaultCommand,
          javaBin = os.Path(sys.props("java.home")) / "bin" / "java",
          classpath = jars,
          mainClass = mainClass,
          jvmArgs = spec.jvmArgs
        )
        ResolvedExecutable.command(wrapper.toString)
      case other =>
        throw IllegalArgumentException(s"Unsupported resolver kind '$other'")
    }

  /** Native executables (e.g. `protoc`) are published as one artifact per platform. Deder fetches only that
    * artifact, through the project's repositories, credentials and cache, and fetches explicitly declared types like
    * `exe`.
    */
  private[protoc] def binaryDeclaration(declaration: String, classifier: PlatformClassifier): String =
    s"$declaration,classifier=${classifier.classifier},type=${classifier.binaryExtension}," +
      s"ext=${classifier.binaryExtension},intransitive"

  private def scalaVersion(module: DederModule): String =
    module match {
      case m: ScalaModule => m.scalaVersion
      case _              => "3.7.4"
    }

  private def materializeExecutable(
      fetched: os.Path,
      executableSubpath: Option[String],
      destination: os.Path
  ): os.Path =
    executableSubpath match {
      case None => fetched
      case Some(entryPath) =>
        if !Set("jar", "zip").contains(fetched.ext.toLowerCase) then
          throw IllegalArgumentException(s"Configured executableSubpath '$entryPath' but fetched file is not an archive: $fetched")
        val zip = java.util.zip.ZipFile(fetched.toIO)
        try {
          val entry = Option(zip.getEntry(entryPath)).getOrElse(
            throw IllegalArgumentException(s"Archive '$fetched' does not contain '$entryPath'")
          )
          os.makeDir.all(destination / os.up)
          val stream = zip.getInputStream(entry)
          try os.write.over(destination, stream.readAllBytes(), createFolders = true)
          finally stream.close()
          destination
        } finally zip.close()
    }

  /** protoc starts a plugin as a single executable without arguments, so a JVM plugin needs a script. */
  private[protoc] def createJvmWrapper(
      workspace: os.Path,
      wrapperName: String,
      javaBin: os.Path,
      classpath: Seq[os.Path],
      mainClass: String,
      jvmArgs: Seq[String]
  ): os.Path = {
    val wrapper = workspace / wrapperName
    val classpathText = classpath.map(_.toString).mkString(java.io.File.pathSeparator)
    val command = (Seq(javaBin.toString) ++ jvmArgs ++ Seq("-cp", classpathText, mainClass)).map(shellQuote)
    val script =
      s"""#!/bin/sh
         |exec ${command.mkString(" ")} "$$@"
         |""".stripMargin
    os.write.over(wrapper, script, createFolders = true)
    ensureExecutable(wrapper)
    wrapper
  }

  private def shellQuote(value: String): String =
    "'" + value.replace("'", "'\\''") + "'"

  private def ensureExecutable(path: os.Path): Unit =
    if os.exists(path) then
      Try(path.toIO.setExecutable(true, false)).getOrElse(false)

  private def resolveProjectPath(moduleRoot: os.Path, pathStr: String): os.Path =
    Try(moduleRoot / os.RelPath(pathStr))
      .orElse(Try(os.Path(pathStr)))
      .getOrElse(throw IllegalArgumentException(s"Invalid executable path '$pathStr'"))
}
