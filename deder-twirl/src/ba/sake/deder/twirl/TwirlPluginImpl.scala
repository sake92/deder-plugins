package ba.sake.deder.twirl

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Twirl

class TwirlPluginImpl extends DederPlugin {
  override def id: String = "twirl"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("TwirlPlugin.pkl", classOf[Twirl]).config
      val sourceFiles = TwirlTasks.sourceFilesTask(config)
      val codegenConfig = TwirlTasks.configTask(config)
      val sourceGenerator =
        TwirlTasks.sourceGeneratorTask(config, sourceFiles, codegenConfig, params.coreTasks.allDependencies)
      Right(PluginSetup(Seq(sourceFiles, codegenConfig, sourceGenerator)))
    } catch {
      case error: Exception => Left(s"Failed to initialize twirl plugin config: ${error.getMessage}")
    }
}
