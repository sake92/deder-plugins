package ba.sake.deder.packager

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.plugins.Packager

object PackagerTasks {

  private val Category = "Packaging"
  private val ModuleTypes: Set[ModuleType] = Set(ModuleType.JAVA, ModuleType.SCALA)

  def all(config: Packager.PackagerPluginConfig, core: CoreTasks): Seq[PluginTask[?]] = {
    val moduleJars = moduleJarsTask(core)
    val stage = stageTask(config, moduleJars, core)
    def docker(name: String, description: String, target: TaskContext[?] => DockerImage.Target) =
      dockerTask(name, description, config, stage, moduleJars, core)(target)
    Seq(
      moduleJars,
      stage,
      zipTask(stage),
      tgzTask(stage),
      docker("dockerImageTar", "Build a container image into a tar file, for `docker load -i`", ctx =>
        DockerImage.Target.Tar(ctx.out / "image.tar")),
      docker("dockerImageBuild", "Build a container image into the local Docker daemon", _ => DockerImage.Target.Daemon),
      docker("dockerImagePush", "Build a container image and push it to its registry", _ => DockerImage.Target.Registry)
    )
  }

  /** Builds a container image of the staged package. */
  def dockerTask(
      name: String,
      description: String,
      config: Packager.PackagerPluginConfig,
      stage: PluginTask[os.Path],
      moduleJars: PluginTask[Seq[os.Path]],
      core: CoreTasks
  )(target: TaskContext[?] => DockerImage.Target): PluginTask[Seq[String]] =
    TaskBuilder[Seq[String]](name)
      .withDescription(description)
      .withCategory(Category)
      .withSupportedModuleTypes(ModuleTypes)
      .dependsOn(stage)
      .dependsOn(moduleJars)
      .dependsOn(core.publishCoordinates)
      .build { ctx =>
        val (stagedDir, jars, coordinates) = ctx.depResults
        val moduleConfig = PackagerConfigNormalizer.normalize(ctx.module.id, config)
        os.makeDir.all(ctx.out)
        val images = DockerImage.build(
          stagedDir = stagedDir,
          moduleJarNames = jars.map(_.last).toSet,
          packageName = moduleConfig.name.getOrElse(ctx.module.id),
          config = moduleConfig.docker,
          version = moduleConfig.version.orElse(coordinates.map(_.version)),
          target = target(ctx),
          log = ctx.log.info
        )
        ctx.log.info(s"Built image ${images.mkString(", ")}")
        images
      }

  /** The JARs of the module and of the modules it depends on, the module's own first. */
  def moduleJarsTask(core: CoreTasks): PluginTask[Seq[os.Path]] =
    TaskBuilder[Seq[os.Path]]("universalModuleJars")
      .withDescription("JARs of the module and of the modules it depends on, for the package's lib directory")
      .withCategory(Category)
      .withSupportedModuleTypes(ModuleTypes)
      .withTransitive(true)
      .dependsOn(core.jar)
      .build { ctx =>
        val Tuple1(jar) = ctx.depResults
        (jar +: ctx.transitiveResults.flatten.flatten).distinct
      }

  /** Lays out the package: `bin/` launchers, `lib/` JARs and the configured extra files. */
  def stageTask(
      config: Packager.PackagerPluginConfig,
      moduleJars: PluginTask[Seq[os.Path]],
      core: CoreTasks
  ): PluginTask[os.Path] =
    TaskBuilder[os.Path]("universalStage")
      .withDescription("Lay out the application with launcher scripts in bin/ and its JARs in lib/")
      .withCategory(Category)
      .withSupportedModuleTypes(ModuleTypes)
      .dependsOn(moduleJars)
      .dependsOn(core.runClasspath)
      .dependsOn(core.mainClass)
      .dependsOn(core.publishCoordinates)
      .build { ctx =>
        val (jars, runClasspath, discoveredMainClass, coordinates) = ctx.depResults
        val moduleConfig = PackagerConfigNormalizer.normalize(ctx.module.id, config)
        val mainClass = moduleConfig.mainClass.orElse(discoveredMainClass).getOrElse(
          throw RuntimeException(
            s"Module ${ctx.module.id} has no main class: set mainClass on the module or in the packager config"
          )
        )
        val name = moduleConfig.name.getOrElse(ctx.module.id)
        val baseName = packageBaseName(name, moduleConfig.version.orElse(coordinates.map(_.version)))
        os.remove.all(ctx.out)
        val dir = ctx.out / baseName
        val lib = libLayout(jars, runClasspath)
        lib.foreach((jar, fileName) => os.copy(jar, dir / "lib" / fileName, createFolders = true))
        val bin = dir / "bin"
        os.write(bin / name, Launchers.unix(mainClass, lib.map(_._2), moduleConfig.jvmOptions), createFolders = true,
          perms = "rwxr-xr-x")
        os.write(bin / s"$name.bat", Launchers.windows(mainClass, moduleConfig.jvmOptions))
        val moduleRoot = ctx.projectRoot / os.RelPath(ctx.module.root)
        moduleConfig.mappings.foreach { (source, target) =>
          val from = moduleRoot / os.RelPath(source)
          if !os.exists(from) then throw RuntimeException(s"Mapped file $from does not exist")
          os.copy(from, dir / os.RelPath(target), createFolders = true, replaceExisting = true)
        }
        ctx.log.info(s"Staged $mainClass with ${lib.size} JAR(s) in ${dir.relativeTo(ctx.projectRoot)}")
        dir
      }

  def zipTask(stage: PluginTask[os.Path]): PluginTask[os.Path] =
    archiveTask("universalZip", "zip", stage)(Archives.zip)

  def tgzTask(stage: PluginTask[os.Path]): PluginTask[os.Path] =
    archiveTask("universalTgz", "tgz", stage)(Archives.tgz)

  private def archiveTask(name: String, ext: String, stage: PluginTask[os.Path])(
      write: (os.Path, String, os.Path) => os.Path
  ): PluginTask[os.Path] =
    TaskBuilder[os.Path](name)
      .withDescription(s"Package the staged application as a .$ext archive")
      .withCategory(Category)
      .withSupportedModuleTypes(ModuleTypes)
      .dependsOn(stage)
      .build { ctx =>
        val Tuple1(dir) = ctx.depResults
        os.makeDir.all(ctx.out)
        val archive = write(dir, dir.last, ctx.out / s"${dir.last}.$ext")
        ctx.log.info(s"Packaged ${archive.relativeTo(ctx.projectRoot)}")
        archive
      }

  private[packager] def packageBaseName(name: String, version: Option[String]): String =
    version.fold(name)(v => s"$name-$v")

  /** JARs to copy into `lib/` with their file names, in classpath order: the module JARs, then the dependency JARs
    * of the runtime classpath. Classes and resource directories on the runtime classpath are already in the module
    * JARs. A file name used twice gets a prefix from its path, so no JAR overwrites another.
    */
  private[packager] def libLayout(moduleJars: Seq[os.Path], runClasspath: Seq[os.Path]): Seq[(os.Path, String)] = {
    val dependencyJars = runClasspath.filter(p => p.ext == "jar" && !os.isDir(p))
    val jars = (moduleJars ++ dependencyJars).distinct
    val used = scala.collection.mutable.Set.empty[String]
    jars.map { jar =>
      val fileName =
        if used.add(jar.last) then jar.last
        else f"${jar.toString.hashCode}%08x-${jar.last}"
      used += fileName
      jar -> fileName
    }
  }
}
