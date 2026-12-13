package ba.sake.deder.protobuf.tasks

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.protobuf.config.ProtobufConfigNormalizer
import ba.sake.deder.protobuf.sources.ProtoInputResolver
import ba.sake.deder.plugins.Protobuf

object ProtoInputTasks {

  val supportedModuleTypes: Set[ModuleType] =
    Set(ModuleType.JAVA, ModuleType.JAVA_TEST, ModuleType.SCALA, ModuleType.SCALA_TEST)

  def protoSourceFilesTask(config: Protobuf.ProtobufPluginConfig): PluginTask[Seq[os.Path]] =
    TaskBuilder
      .sourceFiles("protobufSourceFiles")
      .withSupportedModuleTypes(supportedModuleTypes)
      .withDescription("Discovered local .proto inputs for the module")
      .withCategory("Protobuf")
      .build { ctx =>
        val resolved = ProtobufConfigNormalizer.normalize(ctx.module, config)
        if !resolved.enabled || !resolved.sourceSet.enabled then Seq.empty
        else
          ProtoInputResolver.declaredInputFiles(
            ProtoInputResolver.moduleRoot(ctx.projectRoot, ctx.module),
            resolved.sourceSet,
            resolved.imports
          )
      }
}
