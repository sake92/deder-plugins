package ba.sake.deder.japicmp

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Japicmp

class JapicmpPluginImpl extends DederPlugin {
  override def id: String = "japicmp"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig(classOf[Japicmp]).config
      Right(PluginSetup(JapicmpTasks.all(config, params.coreTasks)))
    } catch {
      case error: Exception => Left(s"Failed to initialize japicmp plugin config: ${error.getMessage}")
    }
}
