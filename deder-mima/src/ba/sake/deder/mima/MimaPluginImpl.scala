package ba.sake.deder.mima

import ba.sake.deder.*
import ba.sake.deder.plugins.Mima

class MimaPluginImpl extends DederPluginApi {
  override def id: String = "mima"

  override def init(params: PluginInitParams): Either[String, Seq[AbstractTask[?]]] =
    try {
      val config = PluginConfigEvaluators
        .evaluate(
          pluginClassLoader = getClass.getClassLoader,
          modulePath = "MimaPlugin.pkl",
          configText = params.configText,
          clazz = classOf[Mima]
        )
        .config
      // Fail fast on unknown problem types instead of at task execution.
      validateFilters(MimaConfigNormalizer.normalize("", config))
      config.modules.keySet.forEach(id => validateFilters(MimaConfigNormalizer.normalize(id, config)))
      Right(Seq(MimaTasks.reportBinaryIssuesTask(config, params.coreTasks)))
    } catch {
      case error: Exception => Left(s"Failed to initialize mima plugin config: ${error.getMessage}")
    }

  private def validateFilters(config: ResolvedMimaConfig): Unit = {
    val all = config.binaryIssueFilters ++ config.backwardIssueFilters.values.flatten ++
      config.forwardIssueFilters.values.flatten
    all.foreach(MimaChecker.toMimaFilter)
  }
}
