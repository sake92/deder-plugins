package ba.sake.deder.openapi4s

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Openapi4s

class Openapi4sPluginImpl extends DederPlugin:
  override val id: String = "openapi4s"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try
      val pluginModule = params.evaluateConfig(classOf[Openapi4s])
      val configTask = Openapi4sGenerationTask.configTask(pluginModule.config)
      val sourceFiles = Openapi4sGenerationTask.sourceFilesTask(pluginModule.config)
      val generate = Openapi4sGenerationTask.make(pluginModule.config, sourceFiles, configTask)
      Right(PluginSetup(Seq(configTask, sourceFiles, generate)))
    catch
      case error: Exception => Left(s"Failed to initialize openapi4s plugin config: ${error.getMessage}")
