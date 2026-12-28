package ba.sake.deder.owasp

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Owasp

class OwaspPluginImpl extends DederPlugin {
  override def id: String = "owasp-dependency-check"
  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("OwaspPlugin.pkl", classOf[Owasp]).config
      val configTask = OwaspTask.configTask(config)
      Right(PluginSetup(Seq(configTask, OwaspTask.make(config, params.coreTasks.runClasspath, configTask))))
    } catch {
      case error: Exception => Left(s"Failed to initialize OWASP plugin config: ${error.getMessage}")
    }
}
