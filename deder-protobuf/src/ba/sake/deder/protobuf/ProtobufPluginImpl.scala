package ba.sake.deder.protobuf

import ba.sake.deder.plugin.*
import ba.sake.deder.protobuf.tasks.{ProtoInputTasks, ProtobufGenerationTasks}
import ba.sake.deder.plugins.Protobuf

class ProtobufPluginImpl extends DederPlugin {
  override def id: String = "protobuf"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val pluginModule = params.evaluateConfig("ProtobufPlugin.pkl", classOf[Protobuf])
      val config = pluginModule.config
      val protoSourceFiles = ProtoInputTasks.protoSourceFilesTask(config)
      val configHash = ProtobufGenerationTasks.configTask(config)
      val sourceGenerator = ProtobufGenerationTasks
        .sourceGeneratorTask(config, protoSourceFiles, configHash, params.coreTasks.allDependencies)
      val resourceGenerator = ProtobufGenerationTasks.resourceGeneratorTask(config, sourceGenerator)
      Right(PluginSetup(Seq(protoSourceFiles, configHash, sourceGenerator, resourceGenerator)))
    } catch {
      case error: Exception =>
        Left(s"Failed to initialize protobuf plugin config: ${error.getMessage}")
    }
}
