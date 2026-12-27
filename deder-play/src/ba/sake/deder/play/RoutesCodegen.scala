package ba.sake.deder.play

import java.io.File
import java.lang.reflect.InvocationTargetException
import java.net.URLClassLoader
import scala.jdk.CollectionConverters.*

/** Compiles Play routes files to Scala (and a few Java) sources.
  *
  * The routes compiler runs in its own classloader, so each module can pick its version (`playVersion`) to match the
  * Play it depends on.
  */
private[play] object RoutesCodegen {

  /** Built for Scala 3, it generates code that compiles with both Scala 2.13 and 3. */
  def compilerDependency(playVersion: String): String =
    s"org.playframework:play-routes-compiler_3:$playVersion"

  /** The routes files directly in `dirs`: `routes` and `<name>.routes`, like in Play's sbt plugin. */
  def collectRoutes(dirs: Seq[os.Path]): Seq[os.Path] =
    dirs
      .filter(os.isDir)
      .flatMap(os.list(_).filter(p => os.isFile(p) && isRoutesFile(p.last)).sorted)
      .distinct

  private def isRoutesFile(name: String): Boolean =
    name == "routes" || (name.endsWith(".routes") && !name.startsWith("."))

  /** Compiles the routes files into `out` with the routes compiler on `compilerClasspath`, and returns the generated
    * files.
    * @throws RoutesCodegenException
    *   when routes files do not compile, with a `file:line:column: message` line for each error
    */
  def compile(
      compilerClasspath: Seq[os.Path],
      routesFiles: Seq[os.Path],
      out: os.Path,
      settings: PlaySettings
  ): Seq[os.Path] = {
    // Two files with the same name generate the same router, the second would silently overwrite the first
    routesFiles.groupBy(_.last).values.find(_.size > 1).foreach { files =>
      throw RoutesCodegenException(s"Routes files with the same name: ${files.mkString(", ")}")
    }
    val loader = URLClassLoader(compilerClasspath.map(_.toNIO.toUri.toURL).toArray, ClassLoader.getPlatformClassLoader)
    try {
      val compiler = IsolatedRoutesCompiler(loader)
      val errors = routesFiles.flatMap(file => compiler.compile(file.toIO, out.toIO, settings))
      if errors.nonEmpty then throw RoutesCodegenException(errors.mkString("\n"))
    } finally loader.close()
    if os.exists(out) then os.walk(out).filter(os.isFile).sorted else Seq.empty
  }

  /** `play.routes.compiler.RoutesCompiler`, loaded by `loader`, called through reflection. */
  private class IsolatedRoutesCompiler(loader: ClassLoader) {
    private def load(name: String): Class[?] = Class.forName(name, true, loader)
    private def module(name: String): AnyRef = load(name + "$").getField("MODULE$").get(null)

    private val compilerModule = module("play.routes.compiler.RoutesCompiler")
    private val generator = module("play.routes.compiler.InjectedRoutesGenerator")
    private val converters = load("scala.jdk.javaapi.CollectionConverters")
    private val seqClass = load("scala.collection.immutable.Seq")
    private val taskConstructor = {
      val flag = classOf[Boolean]
      load("play.routes.compiler.RoutesCompiler$RoutesCompilerTask")
        .getConstructor(classOf[File], seqClass, flag, flag, flag, flag)
    }
    private val compileMethod = compilerModule.getClass.getMethod(
      "compile",
      taskConstructor.getDeclaringClass,
      load("play.routes.compiler.RoutesGenerator"),
      classOf[File]
    )

    /** An immutable Seq of the compiler's Scala library. */
    private def toScalaSeq(values: Seq[String]): AnyRef = {
      val buffer = converters.getMethod("asScala", classOf[java.util.List[?]]).invoke(null, values.asJava)
      load("scala.collection.IterableOnceOps").getMethod("toSeq").invoke(buffer)
    }

    private def toJavaList(scalaSeq: AnyRef): Seq[AnyRef] =
      converters
        .getMethod("asJava", load("scala.collection.Seq"))
        .invoke(null, scalaSeq)
        .asInstanceOf[java.util.List[AnyRef]]
        .asScala
        .toSeq

    /** Compiles one file and returns its errors. */
    def compile(file: File, out: File, settings: PlaySettings): Seq[String] = {
      val task = taskConstructor.newInstance(
        file,
        toScalaSeq(settings.routesImports),
        true,
        settings.reverseRouter,
        settings.jsReverseRouter,
        settings.namespaceReverseRouter
      )
      val result =
        try compileMethod.invoke(compilerModule, task, generator, out)
        catch { case e: InvocationTargetException => throw e.getCause }
      val left = load("scala.util.Left")
      if left.isInstance(result) then toJavaList(left.getMethod("value").invoke(result)).map(formatError)
      else Seq.empty
    }

    /** `error` is a `RoutesCompilationError(source: File, message: String, line: Option[Int], column: Option[Int])`. */
    private def formatError(error: AnyRef): String = {
      def field(name: String): AnyRef = error.getClass.getMethod(name).invoke(error)
      val optionClass = load("scala.Option")
      def position(name: String): Option[AnyRef] = {
        val value = field(name)
        Option.unless(optionClass.getMethod("isEmpty").invoke(value) == java.lang.Boolean.TRUE)(
          optionClass.getMethod("get").invoke(value)
        )
      }
      val location = field("source").asInstanceOf[File].getPath +: Seq("line", "column").flatMap(position)
      s"${location.mkString(":")}: ${field("message")}"
    }
  }
}

private[play] class RoutesCodegenException(message: String) extends RuntimeException(message)
