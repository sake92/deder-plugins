package ba.sake.deder.sourcegen

import ba.sake.deder.plugin.Logger
import ba.sake.deder.plugin.Dependency

object ScriptCompiler:

  /** Compiles the given Scala source files using the provided classpath.
    * Returns Left(errorMessage) on compilation failure, Right(()) on success.
    */
  def compile(
      sourceFiles: Seq[os.Path],
      classpath: String,
      outputDir: os.Path,
      notifications: Logger
  ): Either[String, Unit] =
    if sourceFiles.isEmpty then Right(())
    else
      val sourceArgs = sourceFiles.map(_.toString)
      val allArgs = Array(
        "-classpath", classpath,
        "-d", outputDir.toString
      ) ++ sourceArgs

      val driver = new dotty.tools.dotc.Driver
      val reporter = driver.process(allArgs)

      if reporter.hasErrors then
        val errors = reporter.allErrors.map(e => s"${e.pos}: ${e.message}").mkString("\n")
        Left(s"Compilation failed:\n$errors")
      else Right(())

  /** Resolves scala3-compiler and scala3-library JARs for the given Scala version. */
  def resolveCompilerClasspath(
      resolver: (Seq[Dependency] => Seq[os.Path]),
      scalaVersion: String,
      notifications: Logger
  ): Seq[os.Path] =
    val compilerDep = Dependency(s"org.scala-lang::scala3-compiler:$scalaVersion", scalaVersion)
    resolver(Seq(compilerDep))
