package ba.sake.deder.smithy4s

import ba.sake.deder.config.DederProject.DederModule
import ba.sake.deder.plugins.Smithy4s
import scala.jdk.CollectionConverters.*

/** The plugin config of one module, with `defaults` and the module's override merged. */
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
    val defaults = config.defaults
    val moduleOverride = Option(config.modules.get(moduleId))
    def pick[A](f: Smithy4s.ModuleOverride => A, default: A): A =
      moduleOverride.flatMap(o => Option(f(o))).getOrElse(default)
    def list(f: Smithy4s.ModuleOverride => java.util.List[String], default: java.util.List[String]) =
      pick(f, default).asScala.toSeq.map(_.trim).filter(_.nonEmpty)
    val inputDirs = list(_.inputDirs, defaults.inputDirs)
    Smithy4sSettings(
      enabled = pick(o => o.enabled, java.lang.Boolean.valueOf(defaults.enabled)).booleanValue(),
      smithy4sVersion = pick(_.smithy4sVersion, defaults.smithy4sVersion).trim,
      inputDirs = if inputDirs.isEmpty then Seq(defaultInputDir(moduleSources)) else inputDirs,
      smithyDeps = list(_.smithyDeps, defaults.smithyDeps),
      generateOpenApi =
        pick(o => o.generateOpenApi, java.lang.Boolean.valueOf(defaults.generateOpenApi)).booleanValue(),
      smithyLibrary = pick(o => o.smithyLibrary, java.lang.Boolean.valueOf(defaults.smithyLibrary)).booleanValue(),
      smithyBuild = Option(pick(_.smithyBuild, defaults.smithyBuild)).map(_.trim).filter(_.nonEmpty),
      transformers = list(_.transformers, defaults.transformers),
      extraArgs = pick(_.extraArgs, defaults.extraArgs).asScala.toSeq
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
