package ba.sake.deder.avro

import avrohugger.Generator
import avrohugger.filesorter.AvscFileSorter
import avrohugger.format.{SpecificRecord, Standard}
import avrohugger.types.*
import java.io.{File, FileInputStream}
import java.util.Properties
import org.apache.avro.Schema
import scala.jdk.CollectionConverters.*
import scala.util.Try

/** Runs avrohugger in its own JVM, with avrohugger on the classpath. It must use only the JDK, the Scala library and
  * avrohugger: the plugin API and os-lib are not on its classpath.
  *
  * Argument: a job file, in the format of [[CodegenJob.toProperties]].
  */
object AvroWorker {

  /** Starts the stderr line with the error. */
  val ErrorPrefix = "avrohugger error: "

  def main(args: Array[String]): Unit =
    try {
      val props = Properties()
      val in = FileInputStream(args(0))
      try props.load(in)
      finally in.close()
      generate(props)
      System.exit(0)
    } catch {
      case e: Throwable =>
        val message = Option(e.getMessage).getOrElse(e.toString).linesIterator.map(_.trim).mkString(" ")
        System.err.println(s"$ErrorPrefix$message")
        e.printStackTrace()
        System.exit(1)
    }

  private def generate(props: Properties): Unit = {
    val format = if props.getProperty("format") == "specific" then SpecificRecord else Standard
    val generator = Generator(
      format,
      avroScalaCustomTypes = Some(scalaTypes(props, format.defaultTypes)),
      avroScalaCustomNamespace = prefixed(props, "namespace.").toMap,
      targetScalaPartialVersion = props.getProperty("scalaVersion")
    )
    val out = props.getProperty("out")
    val files = prefixed(props, "file.").map((_, path) => File(path))
    // One file at a time: filesToFiles parses .avdl files in parallel with a shared parser, and does not say which
    // file has an error. The generator remembers the types of the earlier files.
    sorted(files).foreach { file =>
      val knownTypes = generator.schemaParser.getTypes.values.asScala.toList
      at(file) {
        try generator.fileToFile(file, out)
        catch case e: Exception => throw schemaError(file, knownTypes).getOrElse(e)
      }
    }
  }

  /** Avro's own error for a schema file. avrohugger parses a schema with an unknown type a second time, and fails with
    * "Can't redefine" instead of the type's name.
    */
  private def schemaError(file: File, knownTypes: List[Schema]): Option[Throwable] =
    if file.getName.endsWith(".avsc") then
      Try {
        val parser = Schema.Parser()
        parser.addTypes(knownTypes.asJava)
        parser.parse(file)
      }.failed.toOption
    else None

  /** By extension, like the sbt plugin, and a schema after those whose types it uses. Avro resolves the types of the
    * others: `.avdl` files import what they use (`AvdlFileSorter` never returns for an import that is not in its list),
    * protocols and data files are self-contained.
    */
  private def sorted(files: List[File]): List[File] = {
    def withExtension(extension: String) = files.filter(_.getName.endsWith(s".$extension"))
    sortedSchemas(withExtension("avsc")) ++
      withExtension("avdl") ++
      withExtension("avro") ++
      withExtension("avpr")
  }

  /** Like `AvscFileSorter.sortSchemaFiles`, which never returns when files use each other's types. */
  private def sortedSchemas(files: List[File]): List[File] = {
    // Names the file that is not a valid schema
    files.foreach(file => at(file)(AvscFileSorter.usedUnusedSchemas(List(file))))
    def loop(pending: List[File], done: List[File]): List[File] =
      if pending.isEmpty then done
      else {
        val (used, unused) = AvscFileSorter.usedUnusedSchemas(pending)
        if unused.isEmpty then
          throw RuntimeException(
            s"These files use each other's types, move them to one file: ${pending.mkString(", ")}"
          )
        loop(used.toList, unused.toList.reverse ++ done)
      }
    loop(files.sortBy(_.getName), Nil)
  }

  private def at[A](file: File)(body: => A): A =
    try body
    catch case e: Exception => throw RuntimeException(s"$file: ${Option(e.getMessage).getOrElse(e.toString)}", e)

  private def prefixed(props: Properties, prefix: String): List[(String, String)] =
    props.stringPropertyNames.asScala.toList.sorted.collect {
      case key if key.startsWith(prefix) => key.stripPrefix(prefix) -> props.getProperty(key)
    }

  /** `defaults`, with the types set in `props` replaced. */
  private def scalaTypes(props: Properties, defaults: AvroScalaTypes): AvroScalaTypes = {
    def pick[A](field: String, default: A)(types: A*): A =
      Option(props.getProperty(field)).fold(default) { name =>
        types.find(_.toString == name).getOrElse(throw RuntimeException(s"Unknown $field: $name"))
      }
    val rounding = Option(props.getProperty("decimalRoundingMode")).map(BigDecimal.RoundingMode.withName)
    defaults.copy(
      record = pick("recordType", defaults.record)(ScalaCaseClass, ScalaCaseClassWithSchema),
      fixed = pick("fixedType", defaults.fixed)(ScalaCaseClassWrapper, ScalaCaseClassWrapperWithSchema),
      `enum` = pick("enumType", defaults.`enum`)(
        ScalaEnumeration,
        JavaEnum,
        ScalaCaseObjectEnum,
        EnumAsScalaString,
        Scala3Enum
      ),
      union = pick("unionType", defaults.union)(
        OptionEitherShapelessCoproduct,
        OptionShapelessCoproduct,
        OptionalShapelessCoproduct,
        OptionScala3UnionType
      ),
      array = pick("arrayType", defaults.array)(ScalaSeq, ScalaList, ScalaVector, ScalaArray),
      protocol = pick("protocolType", defaults.protocol)(NoTypeGenerated, ScalaADT),
      decimal =
        if props.getProperty("decimalType") == "ScalaBigDecimalWithPrecision" then
          ScalaBigDecimalWithPrecision(rounding)
        else ScalaBigDecimal(rounding),
      date = pick("dateType", defaults.date)(JavaTimeLocalDate, JavaSqlDate, UnderlyingPrimitive),
      timeMillis = pick("timeMillisType", defaults.timeMillis)(JavaTimeLocalTime, JavaSqlTime, UnderlyingPrimitive),
      timeMicros = pick("timeMicrosType", defaults.timeMicros)(JavaTimeLocalTime, UnderlyingPrimitive),
      timestampMillis =
        pick("timestampMillisType", defaults.timestampMillis)(JavaTimeInstant, JavaSqlTimestamp, UnderlyingPrimitive),
      timestampMicros =
        pick("timestampMicrosType", defaults.timestampMicros)(JavaTimeZonedDateTime, UnderlyingPrimitive),
      localTimestampMillis =
        pick("localTimestampMillisType", defaults.localTimestampMillis)(JavaTimeLocalDateTime, UnderlyingPrimitive),
      localTimestampMicros =
        pick("localTimestampMicrosType", defaults.localTimestampMicros)(JavaTimeLocalDateTime, UnderlyingPrimitive)
    )
  }
}
