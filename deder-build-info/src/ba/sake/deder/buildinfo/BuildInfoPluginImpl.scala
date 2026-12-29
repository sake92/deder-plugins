package ba.sake.deder.buildinfo

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Buildinfo

class BuildInfoPluginImpl extends DederPlugin {
  override def id: String = "build-info"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val pluginModule = params.evaluateConfig(classOf[Buildinfo])
      val config = pluginModule.config
      val configTask = BuildInfoGenerationTasks.configTask(config)
      val generator =
        BuildInfoGenerationTasks.sourceGeneratorTask(config, params.coreTasks.publishCoordinates, configTask)
      Right(PluginSetup(Seq(configTask, generator, BuildInfoGenerationTasks.resourceGeneratorTask(generator))))
    } catch {
      case error: Exception =>
        Left(s"Failed to initialize build-info plugin config: ${error.getMessage}")
    }
}
