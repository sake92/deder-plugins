package ba.sake.deder.springboot

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Springboot

class SpringBootPluginImpl extends DederPlugin {
  override def id: String = "spring-boot"

  override def init(ctx: PluginContext): Either[String, PluginSetup] =
    try {
      val config = ctx.evaluateConfig("SpringBootPlugin.pkl", classOf[Springboot]).config
      val core = ctx.coreTasks
      val jarConfig = SpringBootTasks.configTask(config)
      val jar = SpringBootTasks.jarTask(config, core.runClasspath, core.mainClass, jarConfig)
      val run = SpringBootTasks.runTask(config, jar, core.javaHome)
      Right(PluginSetup(Seq(jarConfig, jar, run)))
    } catch {
      case error: Exception =>
        Left(s"Failed to initialize spring-boot plugin config: ${error.getMessage}")
    }
}
