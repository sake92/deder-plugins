package ba.sake.deder.twirl

import ba.sake.deder.config.DederProject.DederModule
import ba.sake.deder.plugins.Twirl
import scala.jdk.CollectionConverters.*

/** The plugin config of one module, from its entry in `modules`, or `defaults` if it has none. */
private[twirl] case class TwirlSettings(
    enabled: Boolean,
    twirlVersion: String,
    inputDirs: Seq[String],
    imports: Seq[String],
    formats: Map[String, String],
    constructorAnnotations: Seq[String]
)

private[twirl] object TwirlSettings {

  /** Template extensions and their format classes, the same as in the sbt and Mill plugins. */
  val defaultFormats: Map[String, String] = Map(
    "html" -> "play.twirl.api.HtmlFormat",
    "txt" -> "play.twirl.api.TxtFormat",
    "xml" -> "play.twirl.api.XmlFormat",
    "js" -> "play.twirl.api.JavaScriptFormat"
  )

  def forModule(module: DederModule, config: Twirl.TwirlPluginConfig): TwirlSettings =
    resolve(module.id, module.sources.asScala.toSeq, config)

  def resolve(moduleId: String, moduleSources: Seq[String], config: Twirl.TwirlPluginConfig): TwirlSettings = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)
    def list(values: java.util.List[String]): Seq[String] = values.asScala.toSeq.map(_.trim).filter(_.nonEmpty)
    val inputDirs = list(module.inputDirs)
    TwirlSettings(
      enabled = module.enabled,
      twirlVersion = module.twirlVersion.trim,
      inputDirs = if inputDirs.isEmpty then Seq(defaultInputDir(moduleSources)) else inputDirs,
      imports = list(module.imports),
      formats = defaultFormats ++ module.formats.asScala.map((ext, format) => ext.trim -> format.trim),
      constructorAnnotations = list(module.constructorAnnotations)
    )
  }

  /** `src/main/twirl` (or `src/test/twirl`) next to Maven-layout sources, `twirl` in the module root otherwise. */
  def defaultInputDir(moduleSources: Seq[String]): String =
    moduleSources.headOption match {
      case Some(MavenSources(sourceSet)) => s"src/$sourceSet/twirl"
      case _                             => "twirl"
    }

  private val MavenSources = """^(?:\./)?src/(main|test)/[^/]+/?$""".r
}
