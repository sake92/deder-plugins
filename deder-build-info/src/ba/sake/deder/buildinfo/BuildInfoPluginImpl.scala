package ba.sake.deder.buildinfo

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Buildinfo

class BuildInfoPluginImpl extends DederPlugin {
  override def id: String = "build-info"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val pluginModule = params.evaluateConfig("BuildInfoPlugin.pkl", classOf[Buildinfo])
      val config = pluginModule.config
      val generator = BuildInfoGenerationTasks.sourceGeneratorTask(config, params.coreTasks.publishCoordinates)
      Right(PluginSetup(Seq(generator)))
    } catch {
      case error: Exception =>
        Left(s"Failed to initialize build-info plugin config: ${error.getMessage}")
    }
}
