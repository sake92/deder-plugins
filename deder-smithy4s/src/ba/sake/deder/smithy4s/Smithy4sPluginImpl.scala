package ba.sake.deder.smithy4s

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Smithy4s

class Smithy4sPluginImpl extends DederPlugin {
  override def id: String = "smithy4s"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("Smithy4sPlugin.pkl", classOf[Smithy4s]).config
      val sourceFiles = Smithy4sTasks.sourceFilesTask(config)
      val codegenConfig = Smithy4sTasks.configTask(config)
      val sourceGenerator =
        Smithy4sTasks.sourceGeneratorTask(config, sourceFiles, codegenConfig, params.coreTasks.allDependencies)
      val resourceGenerator = Smithy4sTasks.resourceGeneratorTask(sourceGenerator, codegenConfig)
      Right(PluginSetup(Seq(sourceFiles, codegenConfig, sourceGenerator, resourceGenerator)))
    } catch {
      case error: Exception => Left(s"Failed to initialize smithy4s plugin config: ${error.getMessage}")
    }
}
