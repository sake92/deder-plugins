package ba.sake.deder.play

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Play

class PlayPluginImpl extends DederPlugin {
  override def id: String = "play"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("PlayPlugin.pkl", classOf[Play]).config
      val playConfig = PlayTasks.configTask(config)
      val routesFiles = PlayTasks.routesFilesTask(config)
      val routes = PlayTasks.routesTask(config, routesFiles, playConfig, params.coreTasks.allDependencies)
      val assetsFiles = PlayTasks.assetsFilesTask(config)
      val assets = PlayTasks.assetsTask(config, assetsFiles, playConfig, params.coreTasks.allDependencies)
      Right(PluginSetup(Seq(playConfig, routesFiles, routes, assetsFiles, assets)))
    } catch {
      case error: Exception => Left(s"Failed to initialize play plugin config: ${error.getMessage}")
    }
}
