package ba.sake.deder.springboot

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.plugins.Springboot

object SpringBootTasks {

  private val supportedModuleTypes: Set[ModuleType] = Set(ModuleType.JAVA, ModuleType.SCALA)

  /** The plugin config is not an input Deder tracks: the cached jar task depends on this task, so it runs again when the
    * config changes.
    */
  def configTask(config: Springboot.SpringBootPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("springBootConfig")
      .withSupportedModuleTypes(supportedModuleTypes)
      .withCategory("SpringBoot")
      .withDescription("The spring-boot plugin config that changes the jar")
      .build(ctx => jarSettings(SpringBootConfigNormalizer.normalize(ctx.module.id, config)))

  /** Everything `springBootRun` uses, so it runs again in watch mode when `jvmOptions` change. A hash, because they can
    * hold secrets and task results are printed and stored on disk.
    */
  def runConfigTask(config: Springboot.SpringBootPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("springBootRunConfig")
      .withSupportedModuleTypes(supportedModuleTypes)
      .withCategory("SpringBoot")
      .withDescription("Hash of the spring-boot plugin config of the module")
      .build(ctx => summon[Hashable[String]].hash(SpringBootConfigNormalizer.normalize(ctx.module.id, config).toString))

  /** Without `jvmOptions`: only `springBootRun` uses them. */
  private[springboot] def jarSettings(resolved: ResolvedSpringBootConfig): String =
    s"enabled=${resolved.enabled} mainClass=${resolved.mainClass.getOrElse("")}"

  /** The JARs of the module and of the modules it depends on, the module's own first. */
  def moduleJarsTask(jarTask: TaskRef[os.Path]): PluginTask[Seq[os.Path]] =
    TaskBuilder[Seq[os.Path]]("springBootModuleJars")
      .withSupportedModuleTypes(supportedModuleTypes)
      .withCategory("SpringBoot")
      .withDescription("JARs of the module and of the modules it depends on")
      .withTransitive(true)
      .dependsOn(jarTask)
      .build { ctx =>
        val Tuple1(jar) = ctx.depResults
        (jar +: ctx.transitiveResults.flatten.flatten).distinct
      }

  /** Builds an executable Spring Boot jar (layout understood by Spring Boot's `JarLauncher`). */
  def jarTask(
      config: Springboot.SpringBootPluginConfig,
      moduleJarsTask: TaskRef[Seq[os.Path]],
      runClasspathTask: TaskRef[Seq[os.Path]],
      finalMainClassTask: TaskRef[Option[String]],
      configTask: TaskRef[String]
  ): PluginTask[os.Path] =
    TaskBuilder[os.Path]("springBootJar")
      .withSupportedModuleTypes(supportedModuleTypes)
      .withCategory("SpringBoot")
      .dependsOn(moduleJarsTask)
      .dependsOn(runClasspathTask)
      .dependsOn(finalMainClassTask)
      .dependsOn(configTask)
      .buildCached { ctx =>
        val (moduleJars, classpath, moduleMainClass, _) = ctx.depResults
        val resolved = SpringBootConfigNormalizer.normalize(ctx.module.id, config)
        require(resolved.enabled, s"spring-boot plugin is disabled for module ${ctx.module.id}")
        val mainClass = resolved.mainClass
          .orElse(moduleMainClass)
          .getOrElse(
            throw new IllegalArgumentException(
              s"No main class found for module ${ctx.module.id}, set `mainClass` in the spring-boot plugin config or in the module"
            )
          )
        val target = ctx.out / s"${ctx.module.id}-spring-boot.jar"
        // Classes and resource directories on the classpath are already in the module JARs
        val dependencyJars = classpath.filter(p => p.ext == "jar" && os.isFile(p))
        SpringBootPackager.pack(target, moduleJars.head, moduleJars.tail ++ dependencyJars, mainClass)
        target
      }

  /** Runs the bundled jar with `java -jar`, i.e. through Spring Boot's launcher and classloader. */
  def runTask(
      config: Springboot.SpringBootPluginConfig,
      jarTask: TaskRef[os.Path],
      javaHomeTask: TaskRef[Option[os.Path]],
      runConfigTask: TaskRef[String]
  ): PluginTask[String] =
    TaskBuilder[String]("springBootRun")
      .withSupportedModuleTypes(supportedModuleTypes)
      .withCategory("SpringBoot")
      .dependsOn(jarTask)
      .dependsOn(javaHomeTask)
      .dependsOn(runConfigTask)
      .build { ctx =>
        val (jar, javaHome, _) = ctx.depResults
        val resolved = SpringBootConfigNormalizer.normalize(ctx.module.id, config)
        // Run by the client, in the user's terminal: the app gets its input and Ctrl-C, and the user sees its output
        ctx.runSubprocess(SubprocessRequest(runCommand(jar, javaHome, resolved.jvmOptions, ctx.args)))
        s"Running $jar"
      }

  private[springboot] def runCommand(
      jar: os.Path,
      javaHome: Option[os.Path],
      jvmOptions: Seq[String],
      args: Seq[String]
  ): Seq[String] = {
    val java = javaHome.map(home => (home / "bin" / "java").toString).getOrElse("java")
    Seq(java) ++ jvmOptions ++ Seq("-jar", jar.toString) ++ args
  }
}
