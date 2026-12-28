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
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)
    val codegen = module.javaCodegen
    ResolvedPklConfig(
      module.enabled,
      trimToOption(module.pklVersion).getOrElse(defaultPklVersion),
      ResolvedJavaCodegen(
        sourceModules = codegen.sourceModules.asScala.toSeq.flatMap(trimToOption),
        // unset or blank means Pkl's default
        nonNullAnnotation = trimToOption(codegen.nonNullAnnotation),
        paramsAnnotation = trimToOption(codegen.paramsAnnotation),
        generateGetters = codegen.generateGetters,
        generateJavadoc = codegen.generateJavadoc,
        implementSerializable = codegen.implementSerializable,
        addGeneratedAnnotation = codegen.addGeneratedAnnotation,
        // sorted so that the command line, and with it the cache key, does not depend on map order
        renames = codegen.renames.asScala.toSeq.sortBy(_._1),
        jvmArgs = codegen.jvmArgs.asScala.toSeq
      )
    )
  }

  private def trimToOption(value: String): Option[String] =
    Option(value).map(_.trim).filter(_.nonEmpty)
}
