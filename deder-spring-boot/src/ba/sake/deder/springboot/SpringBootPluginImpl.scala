package ba.sake.deder.springboot

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Springboot

class SpringBootPluginImpl extends DederPlugin {
  override def id: String = "spring-boot"

  override def init(ctx: PluginContext): Either[String, PluginSetup] =
    try {
      val config = ctx.evaluateConfig("SpringBootPlugin.pkl", classOf[Springboot]).config
      val core = ctx.coreTasks
      val jar = SpringBootTasks.jarTask(config, core.runClasspath, core.mainClass)
      val run = SpringBootTasks.runTask(config, jar, core.javaHome)
      Right(PluginSetup(Seq(jar, run)))
    } catch {
      case error: Exception =>
        Left(s"Failed to initialize spring-boot plugin config: ${error.getMessage}")
    }
}
