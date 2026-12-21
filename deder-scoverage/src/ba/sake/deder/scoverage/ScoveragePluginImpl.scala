package ba.sake.deder.scoverage

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Scoverage

class ScoveragePluginImpl extends DederPlugin {
  override def id: String = "scoverage"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("ScoveragePlugin.pkl", classOf[Scoverage]).config
      Right(PluginSetup(ScoverageTasks.all(config, params.coreTasks)))
    } catch {
      case error: Exception => Left(s"Failed to initialize scoverage plugin config: ${error.getMessage}")
    }
}
