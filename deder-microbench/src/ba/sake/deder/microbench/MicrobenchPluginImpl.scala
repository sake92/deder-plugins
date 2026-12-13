package ba.sake.deder.microbench

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Microbench

class MicrobenchPluginImpl extends DederPlugin {
  override def id: String = "microbench"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("MicrobenchPlugin.pkl", classOf[Microbench])
        .config
      Right(PluginSetup(MicrobenchTasks.generateTask(config, params.coreTasks) +: MicrobenchTasks.runTasks(params, config)))
    } catch {
      case error: Exception => Left(s"Failed to initialize microbench plugin config: ${error.getMessage}")
    }
}
