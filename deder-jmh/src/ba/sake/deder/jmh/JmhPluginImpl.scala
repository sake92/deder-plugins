package ba.sake.deder.jmh

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Jmh

class JmhPluginImpl extends DederPlugin {
  override def id: String = "jmh"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("JmhPlugin.pkl", classOf[Jmh]).config
      val core = params.coreTasks
      val configTask = JmhTasks.configTask(config)
      Right(PluginSetup(Seq(
        configTask,
        JmhTasks.runTask("jmhRun", false, config, configTask, core),
        JmhTasks.runTask("jmhList", true, config, configTask, core)
      )))
    } catch {
      case error: Exception => Left(s"Failed to initialize JMH plugin config: ${error.getMessage}")
    }
}
