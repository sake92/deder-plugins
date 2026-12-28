package ba.sake.deder.javaformat

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Javaformat

class JavaFormatPluginImpl extends DederPlugin {
  override def id: String = "java-format"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig(classOf[Javaformat]).config
      val core = params.coreTasks
      val configTask = JavaFormatTasks.configTask(config)
      Right(
        PluginSetup(
          Seq(
            configTask,
            JavaFormatTasks.formatTask(config, configTask, core),
            JavaFormatTasks.checkTask(config, configTask, core)
          )
        )
      )
    } catch {
      case error: Exception => Left(s"Failed to initialize java-format plugin config: ${error.getMessage}")
    }
}
