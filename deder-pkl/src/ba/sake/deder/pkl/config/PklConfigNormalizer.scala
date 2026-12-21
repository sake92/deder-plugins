package ba.sake.deder.pkl.config

import ba.sake.deder.plugins.Pkl
import scala.jdk.CollectionConverters.*

final case class ResolvedJavaCodegen(
    sourceModules: Seq[String],
    nonNullAnnotation: Option[String],
    paramsAnnotation: Option[String],
    generateGetters: Boolean,
    generateJavadoc: Boolean,
    implementSerializable: Boolean,
    addGeneratedAnnotation: Boolean,
    renames: Seq[(String, String)],
    jvmArgs: Seq[String]
)

final case class ResolvedPklConfig(
    enabled: Boolean,
    pklVersion: String,
    javaCodegen: ResolvedJavaCodegen
)

object PklConfigNormalizer {

  /** Used when the server's Pkl version cannot be read. Keep it at the Pkl version of the Deder release this plugin
    * builds against.
    */
  val FallbackPklVersion = "0.32.2"

  /** The Pkl version of the Deder server: plugins share its Pkl classes, so this is the `pkl-config-java` version the
    * generated code compiles and runs against.
    */
  lazy val serverPklVersion: String = {
    // LinkageError too: if the server ever stopped sharing pkl-core, Release would be missing
    val version =
      try Option(org.pkl.core.Release.current().version().toString)
      catch { case _: LinkageError | _: Exception => None }
    version.map(_.trim).filter(_.nonEmpty).getOrElse(FallbackPklVersion)
  }

  def normalize(moduleId: String, config: Pkl.PklPluginConfig): ResolvedPklConfig =
    normalize(moduleId, config, serverPklVersion)

  def normalize(moduleId: String, config: Pkl.PklPluginConfig, defaultPklVersion: String): ResolvedPklConfig = {
    val defaults = config.defaults
    val overrideConfig = Option(config.modules.get(moduleId))

    val enabled = overrideConfig
      .flatMap(value => Option(value.enabled).map(_.booleanValue()))
      .getOrElse(defaults.enabled)

    val pklVersion = overrideConfig
      .flatMap(value => trimToOption(value.pklVersion))
      .orElse(trimToOption(defaults.pklVersion))
      .getOrElse(defaultPklVersion)

    val codegenOverride = overrideConfig.flatMap(value => Option(value.javaCodegen))
    ResolvedPklConfig(enabled, pklVersion, resolveJavaCodegen(defaults.javaCodegen, codegenOverride))
  }

  private def resolveJavaCodegen(
      defaults: Pkl.JavaCodegen,
      overrideConfig: Option[Pkl.JavaCodegenOverride]
  ): ResolvedJavaCodegen = {
    def overridden[T](field: Pkl.JavaCodegenOverride => T): Option[T] =
      overrideConfig.flatMap(o => Option(field(o)))
    def flag(field: Pkl.JavaCodegenOverride => java.lang.Boolean, default: Boolean): Boolean =
      overridden(field).map(_.booleanValue()).getOrElse(default)

    ResolvedJavaCodegen(
      sourceModules = overridden(_.sourceModules).getOrElse(defaults.sourceModules).asScala.toSeq.flatMap(trimToOption),
      // an annotation set in the override wins even when blank; blank means Pkl's default
      nonNullAnnotation = trimToOption(overridden(_.nonNullAnnotation).getOrElse(defaults.nonNullAnnotation)),
      paramsAnnotation = trimToOption(overridden(_.paramsAnnotation).getOrElse(defaults.paramsAnnotation)),
      generateGetters = flag(_.generateGetters, defaults.generateGetters),
      generateJavadoc = flag(_.generateJavadoc, defaults.generateJavadoc),
      implementSerializable = flag(_.implementSerializable, defaults.implementSerializable),
      addGeneratedAnnotation = flag(_.addGeneratedAnnotation, defaults.addGeneratedAnnotation),
      // sorted so that the command line, and with it the cache key, does not depend on map order
      renames = overridden(_.renames).getOrElse(defaults.renames).asScala.toSeq.sortBy(_._1),
      jvmArgs = overridden(_.jvmArgs).getOrElse(defaults.jvmArgs).asScala.toSeq
    )
  }

  private def trimToOption(value: String): Option[String] =
    Option(value).map(_.trim).filter(_.nonEmpty)
}
