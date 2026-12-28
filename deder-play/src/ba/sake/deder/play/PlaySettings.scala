package ba.sake.deder.play

import ba.sake.deder.plugins.Play
import scala.jdk.CollectionConverters.*

/** The plugin config of one module, from its entry in `modules`, or `defaults` if it has none. */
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
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)
    def list(values: java.util.List[String]): Seq[String] = values.asScala.toSeq.map(_.trim).filter(_.nonEmpty)
    PlaySettings(
      enabled = module.enabled,
      playVersion = module.playVersion.trim,
      routesDirs = list(module.routesDirs),
      routesImports = list(module.routesImports),
      reverseRouter = module.reverseRouter,
      jsReverseRouter = module.jsReverseRouter,
      namespaceReverseRouter = module.namespaceReverseRouter,
      assetsDirs = list(module.assetsDirs)
    )
  }
}
