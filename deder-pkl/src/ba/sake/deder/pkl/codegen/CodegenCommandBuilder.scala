package ba.sake.deder.pkl.codegen

import ba.sake.deder.pkl.config.ResolvedJavaCodegen

object CodegenCommandBuilder {

  val MainClass = "org.pkl.codegen.java.Main"

  /** Coursier declaration of the code generator; a plain Java dependency, no `::`. */
  def dependency(pklVersion: String): String = s"org.pkl-lang:pkl-codegen-java:$pklVersion"

  /** The `pkl-codegen-java` arguments, without the `java -cp ... MainClass` prefix. */
  def codegenArgs(config: ResolvedJavaCodegen, sourceModules: Seq[os.Path], outputDir: os.Path): Seq[String] = {
    val options = Seq.newBuilder[String]
    options ++= Seq("--color=never", "--output-dir", outputDir.toString)
    // A schema in a Pkl project imports its dependencies as `@name/...` (e.g. `@deder/DederPlugins.pkl`).
    // Packages are cached where the Deder server caches them.
    projectDir(sourceModules).foreach(dir => options ++= Seq("--project-dir", dir.toString))
    options ++= Seq("--cache-dir", pklCacheDir.toString)
    config.nonNullAnnotation.foreach(annotation => options += s"--non-null-annotation=$annotation")
    config.paramsAnnotation.foreach(annotation => options += s"--params-annotation=$annotation")
    if config.generateGetters then options += "--generate-getters"
    if config.generateJavadoc then options += "--generate-javadoc"
    if config.implementSerializable then options += "--implement-serializable"
    if config.addGeneratedAnnotation then options += "--add-generated-annotation"
    config.renames.foreach((from, to) => options += s"--rename=$from=$to")
    // Pass modules as file: URIs: Pkl parses a plain Windows path like `D:/a/A.pkl` as a URI with scheme `d`,
    // which its module allowlist rejects.
    options.result() ++ sourceModules.map(_.toNIO.toUri.toString)
  }

  /** The Pkl project (the directory with a `PklProject` file) enclosing the source modules, if any. */
  def projectDir(sourceModules: Seq[os.Path]): Option[os.Path] = {
    def enclosing(file: os.Path): Option[os.Path] =
      Iterator.iterate(file / os.up)(_ / os.up).takeWhile(_.segmentCount > 0).find(dir => os.isFile(dir / "PklProject"))
    sourceModules.flatMap(enclosing).distinct match {
      case Seq()    => None
      case Seq(dir) => Some(dir)
      case dirs =>
        throw IllegalArgumentException(s"Pkl source modules belong to different Pkl projects: ${dirs.mkString(", ")}")
    }
  }

  /** Where the Deder server caches Pkl packages: `pkl/` in Deder's global cache directory, the same as the client's
    * (`$DEDER_CACHE`, or the OS cache directory). System property `deder.pklCacheDir` overrides it, like in the server.
    */
  def pklCacheDir: os.Path =
    Option(System.getProperty("deder.pklCacheDir")).filter(_.nonEmpty).map(os.Path(_)).getOrElse {
      dederCacheDir(sys.env, System.getProperty("os.name", ""), System.getProperty("user.home")) / "pkl"
    }

  /** Deder's global cache directory, the same logic as the client's `ArtifactCache.cacheDir`. */
  def dederCacheDir(env: Map[String, String], osName: String, userHome: String): os.Path = {
    def nonBlank(key: String) = env.get(key).map(_.trim).filter(_.nonEmpty)
    val osLower = osName.toLowerCase(java.util.Locale.ROOT)
    nonBlank("DEDER_CACHE") match {
      case Some(dir) => os.Path(java.nio.file.Paths.get(dir).toAbsolutePath)
      case None if osLower.startsWith("mac") || osLower.startsWith("darwin") =>
        os.Path(userHome) / "Library" / "Caches" / "Deder"
      case None if osLower.startsWith("windows") =>
        val base = nonBlank("LOCALAPPDATA").map(os.Path(_)).getOrElse(os.Path(userHome) / "AppData" / "Local")
        base / "Deder" / "cache"
      case None =>
        // the XDG spec says to ignore relative paths
        nonBlank("XDG_CACHE_HOME").filter(java.nio.file.Paths.get(_).isAbsolute) match {
          case Some(xdg) => os.Path(xdg) / "deder"
          case None      => os.Path(userHome) / ".cache" / "deder"
        }
    }
  }

  def command(
      javaExecutable: os.Path,
      classpath: Seq[os.Path],
      config: ResolvedJavaCodegen,
      sourceModules: Seq[os.Path],
      outputDir: os.Path
  ): Seq[String] =
    Seq(javaExecutable.toString) ++ config.jvmArgs ++
      Seq("-cp", classpath.map(_.toString).mkString(java.io.File.pathSeparator), MainClass) ++
      codegenArgs(config, sourceModules, outputDir)
}
