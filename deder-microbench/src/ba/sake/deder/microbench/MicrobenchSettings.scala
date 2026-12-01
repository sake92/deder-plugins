package ba.sake.deder.microbench

import ba.sake.deder.plugins.Microbench
import scala.jdk.CollectionConverters.*

private[microbench] final case class MicrobenchSettings(
    enabled: Boolean,
    microbenchVersion: String,
    benchmarkClasses: Seq[String],
    excludedClasses: Seq[String],
    jvmOptions: Seq[String],
    node: String,
    nodeOptions: Seq[String]
)

private[microbench] object MicrobenchSettings {
  def forModule(moduleId: String, config: Microbench.MicrobenchPluginConfig): MicrobenchSettings = {
    val defaults = config.defaults
    val overrides = Option(config.modules.get(moduleId))
    def list(
        fromOverride: Microbench.ModuleOverride => java.util.List[String],
        default: java.util.List[String]
    ): Seq[String] =
      overrides.flatMap(o => Option(fromOverride(o))).getOrElse(default).asScala.toSeq
    MicrobenchSettings(
      enabled = overrides.flatMap(o => Option(o.enabled).map(_.booleanValue())).getOrElse(defaults.enabled),
      microbenchVersion = defaults.microbenchVersion,
      benchmarkClasses = list(_.benchmarkClasses, defaults.benchmarkClasses),
      excludedClasses = list(_.excludedClasses, defaults.excludedClasses),
      jvmOptions = list(_.jvmOptions, defaults.jvmOptions),
      node = overrides.flatMap(o => Option(o.node)).getOrElse(defaults.node),
      nodeOptions = list(_.nodeOptions, defaults.nodeOptions)
    )
  }

  /** The SMH library jar of any platform: `microbench_3`, `microbench_native0.5_3` or `microbench_sjs1_3`. */
  def hasLibrary(classpath: Seq[os.Path], version: String): Boolean = {
    val jar = s"""microbench_(?:native[\\d.]+_|sjs[\\d.]+_)?3-${java.util.regex.Pattern.quote(version)}\\.jar""".r
    classpath.exists(p => jar.matches(p.last))
  }
}
