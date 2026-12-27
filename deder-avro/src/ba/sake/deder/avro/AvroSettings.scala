package ba.sake.deder.avro

import ba.sake.deder.config.DederProject.DederModule
import ba.sake.deder.plugins.Avro
import scala.jdk.CollectionConverters.*

/** The plugin config of one module, with `defaults` and the module's override merged.
  * @param types
  *   avrohugger type names by field of the config's `ScalaTypes`, only those that are set, sorted by field
  */
private[avro] case class AvroSettings(
    enabled: Boolean,
    avrohuggerVersion: String,
    inputDirs: Seq[String],
    format: String,
    namespaceMapping: Seq[(String, String)],
    types: Seq[(String, String)]
)

private[avro] object AvroSettings {

  /** Other enum types make avrohugger fail for schemas, and leave the enums out for protocols. */
  private val specificEnumTypes = Set("JavaEnum", "EnumAsScalaString")

  def forModule(module: DederModule, config: Avro.AvroPluginConfig): AvroSettings =
    resolve(module.id, module.sources.asScala.toSeq, config)

  /** @throws IllegalArgumentException for an `enumType` that the format does not support */
  def resolve(moduleId: String, moduleSources: Seq[String], config: Avro.AvroPluginConfig): AvroSettings = {
    val defaults = config.defaults
    val moduleOverride = Option(config.modules.get(moduleId))
    def pick[A](f: Avro.ModuleOverride => A, default: A): A =
      moduleOverride.flatMap(o => Option(f(o))).getOrElse(default)
    val inputDirs = pick(_.inputDirs, defaults.inputDirs).asScala.toSeq.map(_.trim).filter(_.nonEmpty)
    val format = pick(_.format, defaults.format).toString
    val types = typeNames(defaults.types) ++ moduleOverride.map(o => typeNames(o.types)).getOrElse(Map.empty)
    types.get("enumType").filter(_ => format == "specific").foreach { enumType =>
      require(
        specificEnumTypes.contains(enumType),
        s"""Module $moduleId: format "specific" supports only enumType ${specificEnumTypes
            .mkString(" and ")}, not $enumType"""
      )
    }
    AvroSettings(
      enabled = pick(o => o.enabled, java.lang.Boolean.valueOf(defaults.enabled)).booleanValue(),
      avrohuggerVersion = pick(_.avrohuggerVersion, defaults.avrohuggerVersion).trim,
      inputDirs = if inputDirs.isEmpty then Seq(defaultInputDir(moduleSources)) else inputDirs,
      format = format,
      namespaceMapping = pick(_.namespaceMapping, defaults.namespaceMapping).asScala.toSeq.sortBy(_._1),
      types = types.toSeq.sortBy(_._1)
    )
  }

  private def typeNames(types: Avro.ScalaTypes): Map[String, String] =
    Seq[(String, Any)](
      "recordType" -> types.recordType,
      "fixedType" -> types.fixedType,
      "enumType" -> types.enumType,
      "unionType" -> types.unionType,
      "arrayType" -> types.arrayType,
      "protocolType" -> types.protocolType,
      "decimalType" -> types.decimalType,
      "decimalRoundingMode" -> types.decimalRoundingMode,
      "dateType" -> types.dateType,
      "timeMillisType" -> types.timeMillisType,
      "timeMicrosType" -> types.timeMicrosType,
      "timestampMillisType" -> types.timestampMillisType,
      "timestampMicrosType" -> types.timestampMicrosType,
      "localTimestampMillisType" -> types.localTimestampMillisType,
      "localTimestampMicrosType" -> types.localTimestampMicrosType
    ).collect { case (field, value) if value != null => field -> value.toString }.toMap

  /** `src/main/avro` (or `src/test/avro`) next to Maven-layout sources, `avro` in the module root otherwise. */
  def defaultInputDir(moduleSources: Seq[String]): String =
    moduleSources.headOption match {
      case Some(MavenSources(sourceSet)) => s"src/$sourceSet/avro"
      case _                             => "avro"
    }

  private val MavenSources = """^(?:\./)?src/(main|test)/[^/]+/?$""".r
}
