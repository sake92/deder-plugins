package ba.sake.deder.stryker

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Stryker4s

class StrykerPluginImpl extends DederPlugin {
  override def id: String = "stryker4s"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      // the oldest API with TaskContext.compile
      Class.forName("ba.sake.deder.plugin.CompileRequest")
      val config = params.evaluateConfig(classOf[Stryker4s]).config
      Right(PluginSetup(StrykerTasks.all(config, params.coreTasks)))
    } catch {
      case _: ClassNotFoundException => Left("the stryker4s plugin needs Deder 0.29.0 or newer")
      case error: Exception => Left(s"Failed to initialize stryker4s plugin config: ${error.getMessage}")
    }
}
