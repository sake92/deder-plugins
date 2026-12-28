package ba.sake.deder.play

import ba.sake.deder.plugins.Play
import scala.jdk.CollectionConverters.*

/** The plugin config of one module, with `defaults` and the module's override merged. */
private[play] case class PlaySettings(
    enabled: Boolean,
    playVersion: String,
    routesDirs: Seq[String],
    routesImports: Seq[String],
    reverseRouter: Boolean,
    jsReverseRouter: Boolean,
    namespaceReverseRouter: Boolean,
    assetsDirs: Seq[String]
)

private[play] object PlaySettings {

  def resolve(moduleId: String, config: Play.PlayPluginConfig): PlaySettings = {
    val defaults = config.defaults
    val moduleOverride = Option(config.modules.get(moduleId))
    def pick[A](f: Play.ModuleOverride => A, default: A): A =
      moduleOverride.flatMap(o => Option(f(o))).getOrElse(default)
    def flag(f: Play.ModuleOverride => java.lang.Boolean, default: Boolean): Boolean =
      pick(f, java.lang.Boolean.valueOf(default)).booleanValue()
    def list(f: Play.ModuleOverride => java.util.List[String], default: java.util.List[String]) =
      pick(f, default).asScala.toSeq.map(_.trim).filter(_.nonEmpty)
    PlaySettings(
      enabled = flag(_.enabled, defaults.enabled),
      playVersion = pick(_.playVersion, defaults.playVersion).trim,
      routesDirs = list(_.routesDirs, defaults.routesDirs),
      routesImports = list(_.routesImports, defaults.routesImports),
      reverseRouter = flag(_.reverseRouter, defaults.reverseRouter),
      jsReverseRouter = flag(_.jsReverseRouter, defaults.jsReverseRouter),
      namespaceReverseRouter = flag(_.namespaceReverseRouter, defaults.namespaceReverseRouter),
      assetsDirs = list(_.assetsDirs, defaults.assetsDirs)
    )
  }
}
