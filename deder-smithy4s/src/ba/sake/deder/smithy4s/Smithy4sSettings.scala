package ba.sake.deder.smithy4s

import ba.sake.deder.config.DederProject.DederModule
import ba.sake.deder.plugins.Smithy4s
import scala.jdk.CollectionConverters.*

/** The plugin config of one module, from its entry in `modules`, or `defaults` if it has none. */
private[smithy4s] case class Smithy4sSettings(
    enabled: Boolean,
    smithy4sVersion: String,
    inputDirs: Seq[String],
    smithyDeps: Seq[String],
    generateOpenApi: Boolean,
    smithyLibrary: Boolean,
    smithyBuild: Option[String],
    transformers: Seq[String],
    extraArgs: Seq[String]
)

private[smithy4s] object Smithy4sSettings {

  def forModule(module: DederModule, config: Smithy4s.Smithy4sPluginConfig): Smithy4sSettings =
    resolve(module.id, module.sources.asScala.toSeq, config)

  def resolve(moduleId: String, moduleSources: Seq[String], config: Smithy4s.Smithy4sPluginConfig): Smithy4sSettings = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)
    def list(values: java.util.List[String]): Seq[String] = values.asScala.toSeq.map(_.trim).filter(_.nonEmpty)
    val inputDirs = list(module.inputDirs)
    Smithy4sSettings(
      enabled = module.enabled,
      smithy4sVersion = module.smithy4sVersion.trim,
      inputDirs = if inputDirs.isEmpty then Seq(defaultInputDir(moduleSources)) else inputDirs,
      smithyDeps = list(module.smithyDeps),
      generateOpenApi = module.generateOpenApi,
      smithyLibrary = module.smithyLibrary,
      smithyBuild = Option(module.smithyBuild).map(_.trim).filter(_.nonEmpty),
      transformers = list(module.transformers),
      extraArgs = module.extraArgs.asScala.toSeq
    )
  }

  /** `src/main/smithy` (or `src/test/smithy`) next to Maven-layout sources, `smithy` in the module root otherwise. */
  def defaultInputDir(moduleSources: Seq[String]): String =
    moduleSources.headOption match {
      case Some(MavenSources(sourceSet)) => s"src/$sourceSet/smithy"
      case _                             => "smithy"
    }

  private val MavenSources = """^(?:\./)?src/(main|test)/[^/]+/?$""".r
}
