package ba.sake.deder.squery

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Squery

class SqueryPluginImpl extends DederPlugin {
  override def id: String = "squery"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val pluginModule = params.evaluateConfig("SqueryPlugin.pkl", classOf[Squery])
      val configTask = SqueryGenerationTask.configTask(pluginModule.config)
      Right(PluginSetup(Seq(configTask, SqueryGenerationTask.make(pluginModule.config, configTask))))
    } catch {
      case error: Exception => Left(s"Failed to initialize squery plugin config: ${error.getMessage}")
    }
}
