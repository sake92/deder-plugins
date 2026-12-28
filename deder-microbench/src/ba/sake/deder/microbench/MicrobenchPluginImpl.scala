package ba.sake.deder.microbench

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Microbench

class MicrobenchPluginImpl extends DederPlugin {
  override def id: String = "microbench"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("MicrobenchPlugin.pkl", classOf[Microbench])
        .config
      val configTask = MicrobenchTasks.configTask(config)
      val generator = MicrobenchTasks.generateTask(config, configTask, params.coreTasks)
      Right(PluginSetup(Seq(configTask, generator) ++ MicrobenchTasks.runTasks(params, config, configTask)))
    } catch {
      case error: Exception => Left(s"Failed to initialize microbench plugin config: ${error.getMessage}")
    }
}
