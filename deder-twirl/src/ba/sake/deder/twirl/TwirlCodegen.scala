package ba.sake.deder.twirl

import java.io.File
import java.lang.reflect.InvocationTargetException
import java.net.URLClassLoader
import scala.jdk.CollectionConverters.*

/** Compiles Twirl templates to Scala sources.
  *
  * The Twirl compiler runs in its own classloader: the Deder server shares all `scala.` packages with plugins,
  * including its older scala-parser-combinators, which the Twirl compiler cannot run with. That also lets the module
  * pick its Twirl version.
  */
private[twirl] object TwirlCodegen {

  /** A template file, and the input directory its package is relative to. */
  case class Template(file: os.Path, inputDir: os.Path)

  /** Built for Scala 3, it generates Scala 2 or Scala 3 code, depending on the Scala version passed to it. */
  def compilerDependency(twirlVersion: String): String =
    s"org.playframework.twirl:twirl-compiler_3:$twirlVersion"

  /** The extension of a template, e.g. `html` for `index.scala.html`, if the name is `<name>.scala.<extension>`. */
  def templateExtension(path: os.Path): Option[String] =
    path.last.split('.') match {
      case parts if parts.length >= 3 && parts(parts.length - 2) == "scala" && parts.head.nonEmpty =>
        Some(parts.last)
      case _ => None
    }

  /** The templates in `inputDirs` with an extension of `formats`. Hidden files are skipped. */
  def collectTemplates(inputDirs: Seq[os.Path], formats: Map[String, String]): Seq[Template] =
    inputDirs.filter(os.isDir).flatMap { dir =>
      os.walk(dir, skip = _.last.startsWith("."))
        .filter(p => os.isFile(p) && templateExtension(p).exists(formats.contains))
        .sorted
        .map(Template(_, dir))
    }

  /** Imports of a template, with `%format%` replaced by its extension. */
  def formatImports(imports: Seq[String], extension: String): Seq[String] =
    imports.map(_.replace("%format%", extension))

  /** Compiles the templates into `out` with the Twirl compiler on `compilerClasspath`, Scala 3 code for Scala 3
    * modules, and returns the generated files.
    * @throws TwirlCodegenException
    *   for a template that does not compile, with `file:line:column: message`
    */
  def compile(
      compilerClasspath: Seq[os.Path],
      templates: Seq[Template],
      out: os.Path,
      settings: TwirlSettings,
      scalaVersion: String
  ): Seq[os.Path] = {
    val loader = URLClassLoader(compilerClasspath.map(_.toNIO.toUri.toURL).toArray, ClassLoader.getPlatformClassLoader)
    try {
      val compiler = IsolatedTwirlCompiler(loader)
      val imports = compiler.defaultImports(scalaVersion) ++ settings.imports
      templates.foreach { template =>
        val extension = templateExtension(template.file).get
        compiler.compile(
          template.file.toIO,
          template.inputDir.toIO,
          out.toIO,
          settings.formats(extension),
          scalaVersion,
          formatImports(imports, extension),
          settings.constructorAnnotations
        )
      }
    } finally loader.close()
    if os.exists(out) then os.walk(out).filter(_.last.endsWith(".template.scala")).sorted else Seq.empty
  }

  /** `play.twirl.compiler.TwirlCompiler`, loaded by `loader`, called through reflection. */
  private class IsolatedTwirlCompiler(loader: ClassLoader) {
    private def module(name: String): (Class[?], AnyRef) = {
      val cls = Class.forName(name + "$", true, loader)
      cls -> cls.getField("MODULE$").get(null)
    }
    private val (compilerClass, compilerModule) = module("play.twirl.compiler.TwirlCompiler")
    private val (optionClass, optionModule) = module("scala.Option")
    private val (codecClass, codecModule) = module("scala.io.Codec")
    private val converters = Class.forName("scala.jdk.javaapi.CollectionConverters", true, loader)
    private val compileMethod = compilerClass.getMethods
      .find(m => m.getName == "compile" && m.getParameterCount == 9)
      .getOrElse(throw RuntimeException("This Twirl version has no TwirlCompiler.compile with 9 parameters"))

    private def toScalaSeq(values: Seq[String]): AnyRef =
      converters.getMethod("asScala", classOf[java.util.List[?]]).invoke(null, values.asJava)

    def defaultImports(scalaVersion: String): Seq[String] = {
      val imports = compilerClass.getMethod("defaultImports", classOf[String]).invoke(compilerModule, scalaVersion)
      val seqClass = Class.forName("scala.collection.Seq", true, loader)
      converters.getMethod("asJava", seqClass).invoke(null, imports).asInstanceOf[java.util.List[String]].asScala.toSeq
    }

    def compile(
        source: File,
        sourceDirectory: File,
        generatedDirectory: File,
        formatterType: String,
        scalaVersion: String,
        imports: Seq[String],
        constructorAnnotations: Seq[String]
    ): Unit =
      try
        compileMethod.invoke(
          compilerModule,
          source,
          sourceDirectory,
          generatedDirectory,
          formatterType,
          optionClass.getMethod("apply", classOf[Object]).invoke(optionModule, scalaVersion),
          toScalaSeq(imports),
          toScalaSeq(constructorAnnotations),
          codecClass.getMethod("UTF8").invoke(codecModule),
          java.lang.Boolean.FALSE
        )
      catch {
        case e: InvocationTargetException
            if e.getCause.getClass.getName == "play.twirl.compiler.TemplateCompilationError" =>
          val error = e.getCause
          def field(name: String) = error.getClass.getMethod(name).invoke(error)
          throw TwirlCodegenException(
            s"${field("source").asInstanceOf[File].getPath}:${field("line")}:${field("column")}: ${error.getMessage}"
          )
        case e: InvocationTargetException => throw e.getCause
      }
  }
}

private[twirl] class TwirlCodegenException(message: String) extends RuntimeException(message)
