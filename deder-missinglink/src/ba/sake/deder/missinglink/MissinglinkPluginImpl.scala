package ba.sake.deder.missinglink

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Missinglink

class MissinglinkPluginImpl extends DederPlugin {
  override def id: String = "missinglink"

  override def init(params: PluginContext): Either[String, PluginSetup] =
    try {
      val config = params.evaluateConfig("MissinglinkPlugin.pkl", classOf[Missinglink]).config
      val errors = ("" +: config.modules.keySet.asScala.toSeq)
        .flatMap(id => MissinglinkConfigNormalizer.normalize(id, config).validationErrors(id))
      if errors.nonEmpty then Left(s"Invalid missinglink plugin config: ${errors.mkString("; ")}")
      else {
        val configTask = MissinglinkTasks.configTask(config)
        Right(PluginSetup(Seq(configTask, MissinglinkTasks.checkTask(config, configTask, params.coreTasks))))
      }
    } catch {
      case error: Exception => Left(s"Failed to initialize missinglink plugin config: ${error.getMessage}")
    }
}
