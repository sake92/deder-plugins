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
    val options = Options(
      schemaPath = props.getProperty("schemaPath"),
      toPath = props.getProperty("toPath"),
      fmtPath = opt("fmtPath"),
      headers = Option(prefixed("header.").map((name, value) => Header(name, value))).filter(_.nonEmpty),
      packageName = opt("packageName"),
      clientName = opt("clientName"),
      genView = bool("genView"),
      effect = opt("effect"),
      scalarMappings = Option(prefixed("scalar.").toMap).filter(_.nonEmpty),
      imports = Option(prefixed("import.").map(_._2)).filter(_.nonEmpty),
      abstractEffectType = bool("abstractEffectType"),
      splitFiles = bool("splitFiles"),
      enableFmt = bool("enableFmt"),
      extensibleEnums = bool("extensibleEnums"),
      preserveInputNames = bool("preserveInputNames"),
      supportIsRepeatable = bool("supportIsRepeatable"),
      addDerives = bool("addDerives"),
      envForDerives = opt("envForDerives"),
      excludeDeprecated = bool("excludeDeprecated"),
      supportDeprecatedArgs = bool("supportDeprecatedArgs")
    )
    val genType = if props.getProperty("genType") == "schema" then Codegen.GenType.Schema else Codegen.GenType.Client
    zio.Unsafe.unsafe { implicit unsafe =>
      zio.Runtime.default.unsafe.run(Codegen.generate(options, genType)).getOrThrowFiberFailure()
    }
  }
}
