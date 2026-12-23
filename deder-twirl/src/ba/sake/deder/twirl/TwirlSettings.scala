package ba.sake.deder.twirl

import ba.sake.deder.config.DederProject.DederModule
import ba.sake.deder.plugins.Twirl
import scala.jdk.CollectionConverters.*

/** The plugin config of one module, with `defaults` and the module's override merged. */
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
    val defaults = config.defaults
    val moduleOverride = Option(config.modules.get(moduleId))
    def pick[A](f: Twirl.ModuleOverride => A, default: A): A =
      moduleOverride.flatMap(o => Option(f(o))).getOrElse(default)
    def list(f: Twirl.ModuleOverride => java.util.List[String], default: java.util.List[String]) =
      pick(f, default).asScala.toSeq.map(_.trim).filter(_.nonEmpty)
    val inputDirs = list(_.inputDirs, defaults.inputDirs)
    val formats = pick(_.formats, defaults.formats).asScala.toMap.map((ext, format) => ext.trim -> format.trim)
    TwirlSettings(
      enabled = pick(o => o.enabled, java.lang.Boolean.valueOf(defaults.enabled)).booleanValue(),
      twirlVersion = pick(_.twirlVersion, defaults.twirlVersion).trim,
      inputDirs = if inputDirs.isEmpty then Seq(defaultInputDir(moduleSources)) else inputDirs,
      imports = list(_.imports, defaults.imports),
      formats = defaultFormats ++ formats,
      constructorAnnotations = list(_.constructorAnnotations, defaults.constructorAnnotations)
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
