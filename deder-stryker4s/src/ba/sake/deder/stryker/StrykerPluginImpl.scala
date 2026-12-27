package ba.sake.deder.stryker

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Stryker4s

class StrykerPluginImpl extends DederPlugin {
  override def id: String = "stryker4s"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("Stryker4sPlugin.pkl", classOf[Stryker4s]).config
      Right(PluginSetup(StrykerTasks.all(config, params.coreTasks)))
    } catch {
      case error: Exception => Left(s"Failed to initialize stryker4s plugin config: ${error.getMessage}")
    }
}
