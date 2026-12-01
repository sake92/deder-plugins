package ba.sake.deder.microbench

import ba.sake.deder.*
import ba.sake.deder.plugins.Microbench

class MicrobenchPluginImpl extends DederPluginApi {
  override def id: String = "microbench"

  override def init(params: PluginInitParams): Either[String, Seq[AbstractTask[?]]] =
    try {
      val config = PluginConfigEvaluators
        .evaluate(
          pluginClassLoader = getClass.getClassLoader,
          modulePath = "MicrobenchPlugin.pkl",
          configText = params.configText,
          clazz = classOf[Microbench]
        )
        .config
      Right(MicrobenchTasks.generateTask(config, params.coreTasks) +: MicrobenchTasks.runTasks(params, config))
    } catch {
      case error: Exception => Left(s"Failed to initialize microbench plugin config: ${error.getMessage}")
    }
}
