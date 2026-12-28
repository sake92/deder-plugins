package ba.sake.deder.sourcegen

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Sourcegen

class SourcegenPluginImpl extends DederPlugin:

  override val id: String = "sourcegen"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try
      val pluginModule = params.evaluateConfig("SourcegenPlugin.pkl", classOf[Sourcegen])
      val config = pluginModule.config

      val discoverTask = SourcegenGenerationTasks.scriptSourceFilesTask(config)
      val configTask = SourcegenGenerationTasks.configTask(config)
      val generateTask = SourcegenGenerationTasks.sourceGeneratorTask(
        config, discoverTask, configTask, params.coreTasks.allDependencies
      )

      Right(PluginSetup(Seq(discoverTask, configTask, generateTask)))
    catch
      case error: Exception =>
        Left(s"Failed to initialize sourcegen plugin config: ${error.getMessage}")
