package ba.sake.deder.mdoc

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Mdoc

class MdocPluginImpl extends DederPlugin {
  override def id: String = "mdoc"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("MdocPlugin.pkl", classOf[Mdoc]).config
      Right(PluginSetup(MdocTasks.all(config, params.coreTasks)))
    } catch {
      case error: Exception => Left(s"Failed to initialize mdoc plugin config: ${error.getMessage}")
    }
}
