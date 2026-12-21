package ba.sake.deder.packager

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Packager

class PackagerPluginImpl extends DederPlugin {
  override def id: String = "packager"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("PackagerPlugin.pkl", classOf[Packager]).config
      Right(PluginSetup(PackagerTasks.all(config, params.coreTasks)))
    } catch {
      case error: Exception => Left(s"Failed to initialize packager plugin config: ${error.getMessage}")
    }
}
