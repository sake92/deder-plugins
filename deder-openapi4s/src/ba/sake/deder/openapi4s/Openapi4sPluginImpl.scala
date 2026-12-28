package ba.sake.deder.openapi4s

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Openapi4s

class Openapi4sPluginImpl extends DederPlugin:
  override val id: String = "openapi4s"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try
      val pluginModule = params.evaluateConfig("Openapi4sPlugin.pkl", classOf[Openapi4s])
      val configTask = Openapi4sGenerationTask.configTask(pluginModule.config)
      Right(PluginSetup(Seq(configTask, Openapi4sGenerationTask.make(pluginModule.config, configTask))))
    catch
      case error: Exception => Left(s"Failed to initialize openapi4s plugin config: ${error.getMessage}")
