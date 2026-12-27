package ba.sake.deder.avro

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Avro

class AvroPluginImpl extends DederPlugin {
  override def id: String = "avro"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("AvroPlugin.pkl", classOf[Avro]).config
      val sourceFiles = AvroTasks.sourceFilesTask(config)
      val codegenConfig = AvroTasks.configTask(config)
      val sourceGenerator = AvroTasks.sourceGeneratorTask(config, sourceFiles, codegenConfig)
      Right(PluginSetup(Seq(sourceFiles, codegenConfig, sourceGenerator)))
    } catch {
      case error: Exception => Left(s"Failed to initialize avro plugin config: ${error.getMessage}")
    }
}
