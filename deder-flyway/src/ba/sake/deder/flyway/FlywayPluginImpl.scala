package ba.sake.deder.flyway

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Flyway

class FlywayPluginImpl extends DederPlugin {
  override def id: String = "flyway"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val pluginModule = params.evaluateConfig("FlywayPlugin.pkl", classOf[Flyway])
      val config = pluginModule.config
      val classpath = params.coreTasks.runClasspath
      Right(PluginSetup(FlywayTasks.all(config, classpath)))
    } catch {
      case error: Exception => Left(s"Failed to initialize flyway plugin config: ${error.getMessage}")
    }
}
