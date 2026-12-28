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
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)
    MicrobenchSettings(
      enabled = module.enabled,
      microbenchVersion = module.microbenchVersion,
      benchmarkClasses = module.benchmarkClasses.asScala.toSeq,
      excludedClasses = module.excludedClasses.asScala.toSeq,
      jvmOptions = module.jvmOptions.asScala.toSeq,
      node = module.node,
      nodeOptions = module.nodeOptions.asScala.toSeq
    )
  }

  /** The SMH library jar of any platform: `microbench_3`, `microbench_native0.5_3` or `microbench_sjs1_3`. */
  def hasLibrary(classpath: Seq[os.Path], version: String): Boolean = {
    val jar = s"""microbench_(?:native[\\d.]+_|sjs[\\d.]+_)?3-${java.util.regex.Pattern.quote(version)}\\.jar""".r
    classpath.exists(p => jar.matches(p.last))
  }
}
