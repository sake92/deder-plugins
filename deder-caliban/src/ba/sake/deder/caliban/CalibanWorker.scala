package ba.sake.deder.caliban

import caliban.codegen.{Codegen, Options}
import caliban.tools.Header
import java.io.FileInputStream
import java.util.Properties
import scala.jdk.CollectionConverters.*

/** Runs Caliban codegen in its own JVM, with caliban-codegen on the classpath. It must use only the JDK, the Scala
  * library and caliban-codegen: the plugin API and os-lib are not on its classpath.
  *
  * Arguments: job files, one per schema, in the format of [[CodegenJob.toProperties]]. It prints the generated files.
  */
object CalibanWorker {

  /** Starts the stderr line with the error, among scalafmt's and Caliban's own output. */
  val ErrorPrefix = "caliban-codegen error: "

  def main(args: Array[String]): Unit = {
    var schema = ""
    try {
      args.foreach { jobFile =>
        val props = Properties()
        val in = FileInputStream(jobFile)
        try props.load(in)
        finally in.close()
        schema = props.getProperty("schemaPath")
        generate(props).foreach(println)
      }
      System.exit(0)
    } catch {
      case e: Throwable =>
        val cause = Option(e.getCause).filter(_ => e.getClass.getName.contains("FiberFailure")).getOrElse(e)
        System.err.println(s"$ErrorPrefix$schema: ${Option(cause.getMessage).getOrElse(cause.toString)}")
        System.err.println(cause.toString)
        cause.getStackTrace.take(30).foreach(frame => System.err.println(s"  at $frame"))
        System.exit(1)
    }
  }

  private def generate(props: Properties): List[java.io.File] = {
    def opt(key: String) = Option(props.getProperty(key)).filter(_.nonEmpty)
    def bool(key: String) = opt(key).map(_.toBoolean)
    def prefixed(prefix: String) =
      props.stringPropertyNames.asScala.toList.sorted.collect {
        case key if key.startsWith(prefix) => key.stripPrefix(prefix) -> props.getProperty(key)
      }
    // in the order of Options' parameters
    val options = makeOptions(
      props.getProperty("schemaPath"),
      props.getProperty("toPath"),
      opt("fmtPath"),
      Option(prefixed("header.").map((name, value) => Header(name, value))).filter(_.nonEmpty),
      opt("packageName"),
      opt("clientName"),
      bool("genView"),
      opt("effect"),
      Option(prefixed("scalar.").toMap).filter(_.nonEmpty),
      Option(prefixed("import.").map(_._2)).filter(_.nonEmpty),
      bool("abstractEffectType"),
      bool("splitFiles"),
      bool("enableFmt"),
      bool("extensibleEnums"),
      bool("preserveInputNames"),
      bool("supportIsRepeatable"),
      bool("addDerives"),
      opt("envForDerives"),
      bool("excludeDeprecated"),
      bool("supportDeprecatedArgs")
    )
    val genType = if props.getProperty("genType") == "schema" then Codegen.GenType.Schema else Codegen.GenType.Client
    zio.Unsafe.unsafe { implicit unsafe =>
      zio.Runtime.default.unsafe.run(Codegen.generate(options, genType)).getOrThrowFiberFailure()
    }
  }

  /** The module chooses the Caliban version, and newer ones add options at the end: 3.3 has one more than 3.2. So this
    * calls the constructor of the version on the classpath, and leaves out the options that the plugin doesn't know.
    */
  private def makeOptions(known: Any*): Options = {
    val constructor = classOf[Options].getConstructors.head
    val args = known.padTo(constructor.getParameterCount, None).map(_.asInstanceOf[AnyRef])
    constructor.newInstance(args*).asInstanceOf[Options]
  }
}
