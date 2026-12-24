package ba.sake.deder.caliban

import ba.sake.deder.config.DederProject.DederModule
import ba.sake.deder.plugins.Caliban
import scala.jdk.CollectionConverters.*

/** What Caliban generates from one schema, and how: the codegen fields of the config, merged. */
private[caliban] case class CodegenSettings(
    genType: String,
    packageName: String,
    clientName: Option[String],
    genView: Boolean,
    splitFiles: Boolean,
    extensibleEnums: Boolean,
    excludeDeprecated: Boolean,
    effect: Option[String],
    abstractEffectType: Boolean,
    preserveInputNames: Boolean,
    addDerives: Boolean,
    envForDerives: Option[String],
    scalarMappings: Seq[(String, String)],
    imports: Seq[String],
    enableFmt: Boolean,
    scalafmtPath: Option[String]
)

/** A schema with its own settings: a file (relative to the module root) or a URL. */
private[caliban] case class SchemaSettings(
    file: Option[String],
    url: Option[String],
    headers: Seq[(String, String)],
    supportIsRepeatable: Option[Boolean],
    supportDeprecatedArgs: Option[Boolean],
    codegen: CodegenSettings
)

/** The plugin config of one module, with `defaults` and the module's override merged. */
private[caliban] case class CalibanSettings(
    enabled: Boolean,
    calibanVersion: String,
    inputDirs: Seq[String],
    codegen: CodegenSettings,
    schemas: Seq[SchemaSettings]
)

private[caliban] object CalibanSettings {

  def forModule(module: DederModule, config: Caliban.CalibanPluginConfig): CalibanSettings =
    resolve(module.id, module.sources.asScala.toSeq, config)

  /** @throws IllegalArgumentException for a schema with neither or both of `file` and `url` */
  def resolve(moduleId: String, moduleSources: Seq[String], config: Caliban.CalibanPluginConfig): CalibanSettings = {
    val defaults = config.defaults
    val moduleOverride = Option(config.modules.get(moduleId))
    def pick[A](f: Caliban.ModuleOverride => A, default: A): A =
      moduleOverride.flatMap(o => Option(f(o))).getOrElse(default)
    val inputDirs = pick(_.inputDirs, defaults.inputDirs).asScala.toSeq.map(_.trim).filter(_.nonEmpty)
    val codegen = moduleOverride.foldLeft(defaultCodegen(defaults))(overridden)
    val schemas = pick(_.schemas, defaults.schemas).asScala.toSeq.map { schema =>
      val file = Option(schema.file).map(_.trim).filter(_.nonEmpty)
      val url = Option(schema.url).map(_.trim).filter(_.nonEmpty)
      require(file.isDefined != url.isDefined, s"A schema of module $moduleId needs either file or url, not both")
      SchemaSettings(
        file = file,
        url = url,
        headers = schema.headers.asScala.toSeq.sortBy(_._1),
        supportIsRepeatable = Option(schema.supportIsRepeatable).map(_.booleanValue()),
        supportDeprecatedArgs = Option(schema.supportDeprecatedArgs).map(_.booleanValue()),
        codegen = overridden(codegen, schema)
      )
    }
    CalibanSettings(
      enabled = pick(o => o.enabled, java.lang.Boolean.valueOf(defaults.enabled)).booleanValue(),
      calibanVersion = pick(_.calibanVersion, defaults.calibanVersion).trim,
      inputDirs = if inputDirs.isEmpty then Seq(defaultInputDir(moduleSources)) else inputDirs,
      codegen = codegen,
      schemas = schemas
    )
  }

  private def defaultCodegen(d: Caliban.ModuleDefaults): CodegenSettings =
    CodegenSettings(
      genType = d.genType.toString,
      packageName = d.packageName.trim,
      clientName = Option(d.clientName).map(_.trim),
      genView = d.genView,
      splitFiles = d.splitFiles,
      extensibleEnums = d.extensibleEnums,
      excludeDeprecated = d.excludeDeprecated,
      effect = Option(d.effect).map(_.trim),
      abstractEffectType = d.abstractEffectType,
      preserveInputNames = d.preserveInputNames,
      addDerives = d.addDerives,
      envForDerives = Option(d.envForDerives).map(_.trim),
      scalarMappings = d.scalarMappings.asScala.toSeq.sortBy(_._1),
      imports = d.imports.asScala.toSeq.map(_.trim).filter(_.nonEmpty),
      enableFmt = d.enableFmt,
      scalafmtPath = Option(d.scalafmtPath).map(_.trim)
    )

  /** `base`, with each field that `o` sets replaced. */
  private def overridden(base: CodegenSettings, o: Caliban.CodegenOverride): CodegenSettings = {
    def bool(value: java.lang.Boolean, default: Boolean) = Option(value).map(_.booleanValue()).getOrElse(default)
    def str(value: String) = Option(value).map(_.trim)
    CodegenSettings(
      genType = Option(o.genType).map(_.toString).getOrElse(base.genType),
      packageName = str(o.packageName).getOrElse(base.packageName),
      clientName = str(o.clientName).orElse(base.clientName),
      genView = bool(o.genView, base.genView),
      splitFiles = bool(o.splitFiles, base.splitFiles),
      extensibleEnums = bool(o.extensibleEnums, base.extensibleEnums),
      excludeDeprecated = bool(o.excludeDeprecated, base.excludeDeprecated),
      effect = str(o.effect).orElse(base.effect),
      abstractEffectType = bool(o.abstractEffectType, base.abstractEffectType),
      preserveInputNames = bool(o.preserveInputNames, base.preserveInputNames),
      addDerives = bool(o.addDerives, base.addDerives),
      envForDerives = str(o.envForDerives).orElse(base.envForDerives),
      scalarMappings = Option(o.scalarMappings).map(_.asScala.toSeq.sortBy(_._1)).getOrElse(base.scalarMappings),
      imports = Option(o.imports).map(_.asScala.toSeq.map(_.trim).filter(_.nonEmpty)).getOrElse(base.imports),
      enableFmt = bool(o.enableFmt, base.enableFmt),
      scalafmtPath = str(o.scalafmtPath).orElse(base.scalafmtPath)
    )
  }

  /** `src/main/graphql` (or `src/test/graphql`) next to Maven-layout sources, `graphql` in the module root otherwise.
    */
  def defaultInputDir(moduleSources: Seq[String]): String =
    moduleSources.headOption match {
      case Some(MavenSources(sourceSet)) => s"src/$sourceSet/graphql"
      case _                             => "graphql"
    }

  private val MavenSources = """^(?:\./)?src/(main|test)/[^/]+/?$""".r
}
