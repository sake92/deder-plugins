package ba.sake.deder.springboot

import ba.sake.deder.plugin.*
import ba.sake.deder.plugins.Springboot

class SpringBootPluginImpl extends DederPlugin {
  override def id: String = "spring-boot"

  override def init(ctx: PluginContext): Either[String, PluginSetup] =
    try {
      val config = ctx.evaluateConfig(classOf[Springboot]).config
      val core = ctx.coreTasks
      val jarConfig = SpringBootTasks.configTask(config)
      val moduleJars = SpringBootTasks.moduleJarsTask(core.jar)
      val jar = SpringBootTasks.jarTask(config, moduleJars, core.runClasspath, core.mainClass, jarConfig)
      val runConfig = SpringBootTasks.runConfigTask(config)
      val run = SpringBootTasks.runTask(config, jar, core.javaHome, runConfig)
      Right(PluginSetup(Seq(jarConfig, runConfig, moduleJars, jar, run)))
    } catch {
      case error: Exception =>
        Left(s"Failed to initialize spring-boot plugin config: ${error.getMessage}")
    }
}
