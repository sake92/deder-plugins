package ba.sake.deder.stryker

import dotty.tools.dotc.interfaces.{CompilerCallback, Diagnostic, SimpleReporter}
import fs2.io.file.Path
import java.io.File
import java.lang.reflect.InvocationTargetException
import java.net.{URL, URLClassLoader}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import scala.collection.mutable.ListBuffer
import stryker4s.model.CompilerErrMsg

/** A compile error. The line is 1-based, `offset` is in characters from the start of the file. */
private[stryker] final case class CompileError(message: String, file: String, line: Int, offset: Option[Int]) {

  /** Stryker4s removes the mutant at this position. It needs the path relative to the mutated sources. */
  def toStryker(mutatedDir: Path): CompilerErrMsg = {
    val path = Path(file)
    val relative = if path.startsWith(mutatedDir) then mutatedDir.relativize(path) else path
    CompilerErrMsg(message, relative.toString, line, offset)
  }
}

/** Compiles a module with its own Scala compiler, not incrementally. */
private[stryker] object MutatedCompiler {

  /** Compiles into `classesDir`, which is emptied first.
    *
    * @param sources
    *   the module's Scala and Java sources, some of them mutated. Java sources are only type-checked.
    * @param testRunner
    *   has the mutation switch that mutated code reads
    * @return
    *   the errors, none if it compiled
    */
  def compile(
      module: JobModule,
      sources: Seq[String],
      testRunner: Seq[String],
      classesDir: File
  ): Seq[CompileError] = {
    deleteRecursively(classesDir)
    classesDir.mkdirs()
    val classpath = (module.classpath ++ testRunner).distinct.mkString(File.pathSeparator)
    val args = module.scalacOptions ++ Seq("-d", classesDir.getPath, "-classpath", classpath) ++ sources
    if ScalaCompilers.isScala3(module.scalaVersion) then compileScala3(module.compiler, args)
    else compileScala2(module.compiler, args)
  }

  /** In this JVM, with the compiler in its own classloader: its Java interface, made for that, reports the errors. */
  private def compileScala3(compiler: Seq[String], args: Seq[String]): Seq[CompileError] = {
    val errors = ListBuffer.empty[CompileError]
    val reporter = new SimpleReporter {
      def report(diagnostic: Diagnostic): Unit =
        if diagnostic.level == Diagnostic.ERROR then {
          val position = diagnostic.position
          errors += (
            if position.isPresent then {
              val p = position.get
              CompileError(diagnostic.message, p.source.path, p.line + 1, Some(p.point))
            } else CompileError(diagnostic.message, "", 0, None)
          )
        }
    }
    val loader = URLClassLoader(compiler.map(File(_).toURI.toURL).toArray[URL], sharing("dotty.tools.dotc.interfaces."))
    try {
      val process = loader
        .loadClass("dotty.tools.dotc.Main")
        .getMethod("process", classOf[Array[String]], classOf[SimpleReporter], classOf[CompilerCallback])
      process.invoke(null, ("-color:never" +: args).toArray, reporter, null)
    } catch {
      case e: InvocationTargetException => throw RuntimeException(s"The Scala compiler crashed: ${e.getCause}", e.getCause)
    } finally loader.close()
    errors.toSeq
  }

  /** In a new JVM: the Scala 2 compiler has no such interface, so the errors are read from its output. */
  private def compileScala2(compiler: Seq[String], args: Seq[String]): Seq[CompileError] = {
    val argFile = Files.createTempFile("stryker4s-scalac", ".txt")
    val outputFile = Files.createTempFile("stryker4s-scalac", ".log")
    try {
      Files.writeString(argFile, args.map(arg => "\"" + arg.replace("\\", "\\\\") + "\"").mkString("\n"))
      val javaBinary = File(File(sys.props("java.home"), "bin"), "java").getPath
      val classpath = compiler.mkString(File.pathSeparator)
      val process =
        ProcessBuilder(javaBinary, "-Xss8m", "-Dfile.encoding=UTF-8", "-cp", classpath, "scala.tools.nsc.Main", s"@$argFile")
          .redirectErrorStream(true)
          .redirectOutput(outputFile.toFile)
          .start()
      val exitCode =
        try process.waitFor()
        finally process.destroy()
      val output = Files.readString(outputFile, UTF_8)
      val errors = parseScala2Errors(output, file => Files.readString(File(file).toPath, UTF_8))
      if exitCode != 0 && errors.isEmpty then throw RuntimeException(s"Compiling the mutated sources failed:\n$output")
      errors
    } finally {
      Files.deleteIfExists(argFile)
      Files.deleteIfExists(outputFile)
    }
  }

  private val Scala2Error = """(.+\.(?:scala|java)):(\d+): error: (.*)""".r

  /** Reads errors like this, where the caret gives the column:
    * {{{
    * /path/Foo.scala:3: error: type mismatch;
    *  found   : String
    *  required: Int
    *   val x: Int = "a"
    *                ^
    * }}}
    */
  def parseScala2Errors(output: String, readFile: String => String): Seq[CompileError] = {
    val lines = output.linesIterator.toIndexedSeq
    lines.zipWithIndex.collect { case (Scala2Error(file, line, message), i) =>
      val details = lines.drop(i + 1).takeWhile(l => !Scala2Error.matches(l))
      val column = details.find(_.trim == "^").map(_.indexOf('^'))
      val offset = column.map(readFile(file).linesWithSeparators.take(line.toInt - 1).map(_.length).sum + _)
      CompileError(message, file, line.toInt, offset)
    }
  }

  /** A parent classloader that shares only the JDK and the classes with this prefix. */
  def sharing(prefix: String): ClassLoader =
    new ClassLoader(ClassLoader.getPlatformClassLoader) {
      override def findClass(name: String): Class[?] =
        if name.startsWith(prefix) then MutatedCompiler.getClass.getClassLoader.loadClass(name)
        else throw ClassNotFoundException(name)
    }

  private def deleteRecursively(file: File): Unit = {
    Option(file.listFiles).foreach(_.foreach(deleteRecursively))
    file.delete()
  }
}
