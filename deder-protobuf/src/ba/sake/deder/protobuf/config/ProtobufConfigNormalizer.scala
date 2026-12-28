package ba.sake.deder.protobuf.config

import ba.sake.deder.plugins.Protobuf
import ba.sake.deder.config.DederProject.{DederModule, JavaModule, JavaTestModule, ScalaModule, ScalaTestModule}
import scala.jdk.CollectionConverters.*
import ba.sake.deder.protobuf.protoc.*

final case class ResolverSpec(
    kind: String,
    command: String,
    path: Option[String],
    dependency: Option[String],
    mainClass: Option[String],
    jvmArgs: Seq[String],
    executableSubpath: Option[String],
    url: Option[String],
    digest: Option[String],
    sanctionedExecutablePath: Option[String],
    skipOnUnsupportedPlatform: Boolean
)

final case class ConfiguredBuiltinTarget(
    name: String,
    options: Option[String],
    outputDir: Option[String]
)

final case class ConfiguredPluginTarget(
    name: String,
    options: Option[String],
    outputDir: Option[String],
    resolver: ResolverSpec
)

final case class ConfiguredDescriptor(
    fileName: String,
    includeImports: Boolean,
    includeSourceInfo: Boolean
)

final case class ResolvedSourceSetConfig(
    enabled: Boolean,
    sourceDirs: Seq[String],
    includeGlobs: Seq[String],
    excludeGlobs: Seq[String],
    extraImportPaths: Seq[String],
    extraImportDeps: Seq[String],
    extraArgs: Seq[String],
    env: Map[String, String]
)

final case class ResolvedImportConfig(
    includeProjectDependencies: Boolean,
    dependencyArtifacts: Seq[String],
    paths: Seq[String]
)

final case class ResolvedModuleConfig(
    enabled: Boolean,
    sourceSetKind: SourceSetKind,
    sourceSet: ResolvedSourceSetConfig,
    protoc: ResolverSpec,
    builtins: Seq[ConfiguredBuiltinTarget],
    plugins: Seq[ConfiguredPluginTarget],
    imports: ResolvedImportConfig,
    descriptor: Option[ConfiguredDescriptor]
)

object ProtobufConfigNormalizer {

  def normalize(module: DederModule, config: Protobuf.ProtobufPluginConfig): ResolvedModuleConfig =
    module match {
      case m: ScalaTestModule =>
        normalize(m.id, m.sources.asScala.toSeq, m.resources.asScala.toSeq, SourceSetKind.Test, config)
      case m: JavaTestModule =>
        normalize(m.id, m.sources.asScala.toSeq, m.resources.asScala.toSeq, SourceSetKind.Test, config)
      case m: ScalaModule =>
        normalize(m.id, m.sources.asScala.toSeq, m.resources.asScala.toSeq, SourceSetKind.Main, config)
      case m: JavaModule =>
        normalize(m.id, m.sources.asScala.toSeq, m.resources.asScala.toSeq, SourceSetKind.Main, config)
      case other =>
        throw IllegalArgumentException(s"Unsupported module type for protobuf generation: ${other.getClass.getName}")
    }

  def normalize(
      moduleId: String,
      sources: Seq[String],
      resources: Seq[String],
      sourceSetKind: SourceSetKind,
      config: Protobuf.ProtobufPluginConfig
  ): ResolvedModuleConfig = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)
    val layout = ModuleLayoutInference.infer(sources, resources)
    val sourceSet = if sourceSetKind == SourceSetKind.Main then module.main else module.test

    ResolvedModuleConfig(
      enabled = module.enabled,
      sourceSetKind = sourceSetKind,
      sourceSet = ResolvedSourceSetConfig(
        enabled = sourceSet.enabled,
        sourceDirs = strings(sourceSet.sourceDirs, ModuleLayoutInference.defaultProtoSourceDirs(layout, sourceSetKind)),
        includeGlobs = strings(sourceSet.includeGlobs, Seq("**/*.proto")),
        excludeGlobs = strings(sourceSet.excludeGlobs),
        extraImportPaths = strings(sourceSet.extraImportPaths),
        extraImportDeps = strings(sourceSet.extraImportDeps),
        extraArgs = strings(sourceSet.extraArgs),
        env = sourceSet.env.asScala.toMap.view
          .mapValues(_.trim)
          .toMap
          .filter { case (key, value) => key.trim.nonEmpty && value.nonEmpty }
      ),
      protoc = toResolverSpec(module.protoc, defaultCommand = "protoc"),
      builtins = module.builtins.asScala.toSeq.map(target =>
        ConfiguredBuiltinTarget(
          name = target.name,
          options = trimToOption(target.options),
          outputDir = trimToOption(target.outputDir)
        )
      ),
      plugins = module.plugins.asScala.toSeq.map(target =>
        ConfiguredPluginTarget(
          name = target.name,
          options = trimToOption(target.options),
          outputDir = trimToOption(target.outputDir),
          resolver = toResolverSpec(target.resolver, defaultCommand = s"protoc-gen-${target.name}")
        )
      ),
      imports = ResolvedImportConfig(
        includeProjectDependencies = module.imports.includeProjectDependencies,
        dependencyArtifacts = strings(module.imports.dependencyArtifacts),
        paths = strings(module.imports.paths)
      ),
      descriptor = Option(module.descriptor).map(value =>
        ConfiguredDescriptor(
          fileName = value.fileName,
          includeImports = value.includeImports,
          includeSourceInfo = value.includeSourceInfo
        )
      )
    )
  }

  private def toResolverSpec(config: Protobuf.ResolverConfig, defaultCommand: String): ResolverSpec = {
    validateDeferredOptions(config)
    val command = trimToOption(config.command).getOrElse(defaultCommand)
    ResolverSpec(
      kind = config.kind.toString.toLowerCase.replace('_', '-'),
      command = command,
      path = trimToOption(config.path),
      dependency = trimToOption(config.dependency),
      mainClass = trimToOption(config.mainClass),
      jvmArgs = config.jvmArgs.asScala.toSeq,
      executableSubpath = trimToOption(config.executableSubpath),
      url = trimToOption(config.url),
      digest = trimToOption(config.digest),
      sanctionedExecutablePath = trimToOption(config.sanctionedExecutablePath),
      skipOnUnsupportedPlatform = config.skipOnUnsupportedPlatform
    )
  }

  private def validateDeferredOptions(config: Protobuf.ResolverConfig): Unit = {
    if config.url != null then
      throw IllegalArgumentException("URL-based resolver config is not supported in the MVP implementation")
    if config.digest != null then
      throw IllegalArgumentException("Digest verification is not supported in the MVP implementation")
    if config.sanctionedExecutablePath != null then
      throw IllegalArgumentException("Sanctioned executable paths are not supported in the MVP implementation")
    if config.skipOnUnsupportedPlatform then
      throw IllegalArgumentException("skipOnUnsupportedPlatform is reserved for a future parity follow-up")
  }

  private def trimToOption(value: String): Option[String] =
    Option(value).map(_.trim).filter(_.nonEmpty)

  /** `values`, or `fallback` if there are none. */
  private def strings(values: java.util.List[String], fallback: Seq[String] = Seq.empty): Seq[String] =
    (if values.isEmpty then fallback else values.asScala.toSeq).map(_.trim).filter(_.nonEmpty).distinct
}
