package ba.sake.deder.jacoco

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Jacoco

class JacocoPluginImpl extends DederPlugin {
  override def id: String = "jacoco"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("JacocoPlugin.pkl", classOf[Jacoco]).config
      Right(PluginSetup(JacocoTasks.all(config, params.coreTasks)))
    } catch {
      case error: Exception => Left(s"Failed to initialize jacoco plugin config: ${error.getMessage}")
    }
}
