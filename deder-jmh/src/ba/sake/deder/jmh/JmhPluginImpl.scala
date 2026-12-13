package ba.sake.deder.jmh

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Jmh

class JmhPluginImpl extends DederPlugin {
  override def id: String = "jmh"

  override def init(params: PluginContext): Either[String, Seq[PluginTask[?]]] =
    try {
      val config = params.evaluateConfig("JmhPlugin.pkl", classOf[Jmh]).config
      val core = params.coreTasks
      Right(Seq(
        JmhTasks.runTask("jmhRun", false, config, core),
        JmhTasks.runTask("jmhList", true, config, core)
      ))
    } catch {
      case error: Exception => Left(s"Failed to initialize JMH plugin config: ${error.getMessage}")
    }
}
