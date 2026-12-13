package ba.sake.deder.mima

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Mima

class MimaPluginImpl extends DederPlugin {
  override def id: String = "mima"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("MimaPlugin.pkl", classOf[Mima])
        .config
      // Fail fast on unknown problem types instead of at task execution.
      validateFilters(MimaConfigNormalizer.normalize("", config))
      config.modules.keySet.forEach(id => validateFilters(MimaConfigNormalizer.normalize(id, config)))
      Right(PluginSetup(Seq(MimaTasks.reportBinaryIssuesTask(config, params.coreTasks))))
    } catch {
      case error: Exception => Left(s"Failed to initialize mima plugin config: ${error.getMessage}")
    }

  private def validateFilters(config: ResolvedMimaConfig): Unit = {
    val all = config.binaryIssueFilters ++ config.backwardIssueFilters.values.flatten ++
      config.forwardIssueFilters.values.flatten
    all.foreach(MimaChecker.toMimaFilter)
  }
}
