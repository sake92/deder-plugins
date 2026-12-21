package ba.sake.deder.scoverage

import java.io.File

/** Builds the compiler invocation that compiles a module's sources with coverage instrumentation, into a separate
  * directory, so the module's normal classes are never touched.
  */
object Instrumenter {

  def isScala3(scalaVersion: String): Boolean = scalaVersion.startsWith("3.")

  /** The Scala compiler, to run in a forked JVM. */
  def compilerDependency(scalaVersion: String): String =
    if isScala3(scalaVersion) then s"org.scala-lang::scala3-compiler:$scalaVersion"
    else s"org.scala-lang:scala-compiler:$scalaVersion"

  def compilerMainClass(scalaVersion: String): String =
    if isScala3(scalaVersion) then "dotty.tools.dotc.Main" else "scala.tools.nsc.Main"

  /** The scoverage compiler plugin and the libraries it loads, for Scala 2 only. */
  def scala2PluginDependencies(scoverageVersion: String): Seq[String] = Seq(
    s"org.scoverage:::scalac-scoverage-plugin:$scoverageVersion,intransitive",
    s"org.scoverage::scalac-scoverage-domain:$scoverageVersion,intransitive",
    s"org.scoverage::scalac-scoverage-serializer:$scoverageVersion,intransitive"
  )

  /** What instrumented code calls at runtime, for Scala 2 only: Scala 3 has it in its standard library. */
  def scala2RuntimeDependency(scoverageVersion: String): String =
    s"org.scoverage::scalac-scoverage-runtime:$scoverageVersion,intransitive"

  /** Options the instrumented compile sets itself, so they are dropped from the module's `scalacOptions`. */
  private val ownOptionPrefixes = Seq("-coverage-", "-sourceroot", "-semanticdb", "-Xsemanticdb", "-P:semanticdb")
  private val ownOptionsWithValue = Set("-d", "-classpath", "-cp", "-sourceroot")

  private[scoverage] def filterOptions(scalacOptions: Seq[String]): Seq[String] = {
    val result = Seq.newBuilder[String]
    var skipNext = false
    scalacOptions.foreach { option =>
      if skipNext then skipNext = false
      else if ownOptionsWithValue(option) then skipNext = true
      else if !ownOptionPrefixes.exists(option.startsWith) then result += option
    }
    result.result()
  }

  /** Compiler arguments, one per element. The sources are the module's `.scala` and `.java` files: Java sources are
    * only type-checked, their classes come from the module's normal classes directory on `classpath`.
    */
  def compilerArgs(
      scalaVersion: String,
      config: ResolvedScoverageConfig,
      scalacOptions: Seq[String],
      scalacPlugins: Seq[os.Path],
      scoveragePlugin: Seq[os.Path],
      classpath: Seq[os.Path],
      outputDir: os.Path,
      dataDir: os.Path,
      sourceRoot: os.Path,
      sources: Seq[os.Path]
  ): Seq[String] = {
    val coverageOptions =
      if isScala3(scalaVersion) then
        Seq(s"-coverage-out:$dataDir", "-sourceroot", sourceRoot.toString) ++
          Option.when(config.excludedPackages.nonEmpty)(
            s"-coverage-exclude-classlikes:${config.excludedPackages.mkString(",")}"
          ) ++
          Option.when(config.excludedFiles.nonEmpty)(s"-coverage-exclude-files:${config.excludedFiles.mkString(",")}")
      else
        Seq(
          s"-Xplugin:${scoveragePlugin.mkString(File.pathSeparator)}",
          s"-P:scoverage:dataDir:$dataDir",
          s"-P:scoverage:sourceRoot:$sourceRoot"
        ) ++
          Option.when(config.excludedPackages.nonEmpty)(
            s"-P:scoverage:excludedPackages:${config.excludedPackages.mkString(";")}"
          ) ++
          Option.when(config.excludedFiles.nonEmpty)(s"-P:scoverage:excludedFiles:${config.excludedFiles.mkString(";")}")
    filterOptions(scalacOptions) ++
      scalacPlugins.map(p => s"-Xplugin:$p") ++
      coverageOptions ++
      Seq("-d", outputDir.toString, "-classpath", classpath.mkString(File.pathSeparator)) ++
      sources.map(_.toString)
  }

  /** An argument file for the compiler: one argument per line, quoted when it contains whitespace. */
  def argfileContent(args: Seq[String]): String =
    args.map(arg => if arg.exists(_.isWhitespace) then "\"" + arg + "\"" else arg).mkString("", "\n", "\n")
}
