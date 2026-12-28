package ba.sake.deder.header

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Header

class HeaderPluginImpl extends DederPlugin {
  override def id: String = "header"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("HeaderPlugin.pkl", classOf[Header]).config
      val core = params.coreTasks
      val configTask = HeaderTasks.configTask(config)
      Right(PluginSetup(Seq(
        configTask,
        HeaderTasks.checkTask(config, configTask, core),
        HeaderTasks.createTask(config, configTask, core)
      )))
    } catch {
      case error: Exception =>
        Left(s"Failed to initialize header plugin config: ${error.getMessage}")
    }
}
