package ba.sake.deder.owasp

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Owasp

class OwaspPluginImpl extends DederPlugin {
  override def id: String = "owasp-dependency-check"
  override def init(params: PluginContext): Either[String, Seq[PluginTask[?]]] =
    try {
      val config = params.evaluateConfig("OwaspPlugin.pkl", classOf[Owasp]).config
      Right(Seq(OwaspTask.make(config, params.coreTasks.runClasspath)))
    } catch {
      case error: Exception => Left(s"Failed to initialize OWASP plugin config: ${error.getMessage}")
    }
}
