package ba.sake.deder.caliban

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Caliban

class CalibanPluginImpl extends DederPlugin {
  override def id: String = "caliban"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("CalibanPlugin.pkl", classOf[Caliban]).config
      val sourceFiles = CalibanTasks.sourceFilesTask(config)
      val codegenConfig = CalibanTasks.configTask(config)
      val sourceGenerator =
        CalibanTasks.sourceGeneratorTask(config, sourceFiles, codegenConfig, params.coreTasks.allDependencies)
      Right(PluginSetup(Seq(sourceFiles, codegenConfig, sourceGenerator)))
    } catch {
      case error: Exception => Left(s"Failed to initialize caliban plugin config: ${error.getMessage}")
    }
}
