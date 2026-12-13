package ba.sake.deder.squery

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Squery

class SqueryPluginImpl extends DederPlugin {
  override def id: String = "squery"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val pluginModule = params.evaluateConfig("SqueryPlugin.pkl", classOf[Squery])
      Right(PluginSetup(Seq(SqueryGenerationTask.make(pluginModule.config))))
    } catch {
      case error: Exception => Left(s"Failed to initialize squery plugin config: ${error.getMessage}")
    }
}
