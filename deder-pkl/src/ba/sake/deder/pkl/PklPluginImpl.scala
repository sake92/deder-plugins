package ba.sake.deder.pkl

import ba.sake.deder.plugin.*
import ba.sake.deder.pkl.tasks.PklTasks
import ba.sake.deder.plugins.Pkl

class PklPluginImpl extends DederPlugin {
  override def id: String = "pkl"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("PklPlugin.pkl", classOf[Pkl]).config
      val sourceFiles = PklTasks.sourceFilesTask(config)
      val codegenConfig = PklTasks.configTask(config)
      val javaCodegen = PklTasks.javaCodegenTask(config, sourceFiles, codegenConfig, params.coreTasks.javaHome)
      val javaCodegenResources = PklTasks.javaCodegenResourcesTask(javaCodegen)
      Right(PluginSetup(Seq(sourceFiles, codegenConfig, javaCodegen, javaCodegenResources)))
    } catch {
      case error: Exception =>
        Left(s"Failed to initialize pkl plugin config: ${error.getMessage}")
    }
}
