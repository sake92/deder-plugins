package ba.sake.deder.packager

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.ModuleType
import ba.sake.deder.plugins.Packager

object PackagerTasks {

  private val Category = "Packaging"
  private val ModuleTypes: Set[ModuleType] = Set(ModuleType.JAVA, ModuleType.SCALA)

  def all(config: Packager.PackagerPluginConfig, core: CoreTasks): Seq[PluginTask[?]] = {
    val pluginConfig = configTask(config)
    val moduleJars = moduleJarsTask(core)
    val jlink = jlinkTask(config, pluginConfig, moduleJars, core)
    val stage = stageTask(config, pluginConfig, moduleJars, jlink, core)
    def docker(name: String, description: String, target: TaskContext[?] => DockerImage.Target) =
      dockerTask(name, description, config, pluginConfig, stage, moduleJars, core)(target)
    Seq(
      pluginConfig,
      moduleJars,
      jlink,
      stage,
      zipTask(stage),
      tgzTask(stage),
      debianTask(config, pluginConfig, stage, core),
      jpackageTask(config, pluginConfig, moduleJars, jlink, core),
      docker("dockerImageTar", "Build a container image into a tar file, for `docker load -i`", ctx =>
        DockerImage.Target.Tar(ctx.out / "image.tar")),
      docker("dockerImageBuild", "Build a container image into the local Docker daemon", _ => DockerImage.Target.Daemon),
      docker("dockerImagePush", "Build a container image and push it to its registry", _ => DockerImage.Target.Registry)
    )
  }

  /** The tasks that read the config depend on this task, so they run again in watch mode when the config changes. A
    * hash, because the config can hold secrets and task results are printed and stored on disk.
    */
  def configTask(config: Packager.PackagerPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("packagerConfig")
      .withSupportedModuleTypes(ModuleTypes)
      .withDescription("Hash of the packager plugin config of the module")
      .withCategory(Category)
      .build(ctx => summon[Hashable[String]].hash(PackagerConfigNormalizer.normalize(ctx.module.id, config).toString))

  /** Builds a container image of the staged package. */
  def dockerTask(
      name: String,
      description: String,
      config: Packager.PackagerPluginConfig,
      configTask: TaskRef[String],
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
      .dependsOn(core.runClasspath)
      .dependsOn(core.mainClass)
      .dependsOn(configTask)
      .build { ctx =>
        val (stagedDir, jars, coordinates, runClasspath, discoveredMainClass, _) = ctx.depResults
        val moduleConfig = PackagerConfigNormalizer.normalize(ctx.module.id, config)
        os.makeDir.all(ctx.out)
        val images = DockerImage.build(
          stagedDir = stagedDir,
          moduleJarNames = jars.map(_.last).toSet,
          packageName = moduleConfig.name.getOrElse(ctx.module.id),
          mainClass = resolveMainClass(ctx.module.id, moduleConfig, discoveredMainClass),
          classpath = moduleConfig.extraClasspath ++ libLayout(jars, runClasspath).map("lib/" + _._2),
          jvmOptions = moduleConfig.jvmOptions,
          config = moduleConfig.docker,
          version = moduleConfig.version.orElse(coordinates.map(_.version)),
          target = target(ctx),
          workDir = ctx.out,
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

  /** Makes the bundled Java runtime, when `jlink` is on. Reuses the one made last time if nothing changed: most
    * of the plugin's config does not affect it, so this task keeps its own cache key.
    */
  def jlinkTask(
      config: Packager.PackagerPluginConfig,
      configTask: TaskRef[String],
      moduleJars: PluginTask[Seq[os.Path]],
      core: CoreTasks
  ): PluginTask[Option[os.Path]] =
    TaskBuilder[Option[os.Path]]("universalJlink")
      .withDescription("Make a Java runtime with only the modules the application needs, when jlink is on")
      .withCategory(Category)
      .withSupportedModuleTypes(ModuleTypes)
      .dependsOn(moduleJars)
      .dependsOn(core.runClasspath)
      .dependsOn(core.javaHome)
      .dependsOn(configTask)
      .build { ctx =>
        val (jars, runClasspath, javaHome, _) = ctx.depResults
        val jlink = PackagerConfigNormalizer.normalize(ctx.module.id, config).jlink
        Option.when(jlink.enabled) {
          val jdk = Jlink.jdkHome(javaHome)
          val allJars = libLayout(jars, runClasspath).map(_._1)
          val runtime = ctx.out / "jre"
          val keyFile = ctx.out / "cache-key.txt"
          val key = Jlink.cacheKey(jdk, allJars, jlink.modules, jlink.options)
          if !os.exists(runtime) || !os.exists(keyFile) || os.read(keyFile) != key then {
            os.remove.all(ctx.out)
            os.makeDir.all(ctx.out)
            val modules = (Jlink.requiredModules(jdk, allJars) ++ jlink.modules).distinct
            ctx.log.info(s"Making a Java runtime with ${modules.mkString(", ")}")
            Jlink.link(jdk, modules, jlink.options, runtime)
            os.write(keyFile, key)
          }
          runtime
        }
      }

  /** Lays out the package: `bin/` launchers, `lib/` JARs, the bundled runtime and the configured extra files. */
  def stageTask(
      config: Packager.PackagerPluginConfig,
      configTask: TaskRef[String],
      moduleJars: PluginTask[Seq[os.Path]],
      jlink: PluginTask[Option[os.Path]],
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
      .dependsOn(jlink)
      .dependsOn(configTask)
      .build { ctx =>
        val (jars, runClasspath, discoveredMainClass, coordinates, runtime, _) = ctx.depResults
        val moduleConfig = PackagerConfigNormalizer.normalize(ctx.module.id, config)
        val mainClass = resolveMainClass(ctx.module.id, moduleConfig, discoveredMainClass)
        val name = moduleConfig.name.getOrElse(ctx.module.id)
        val baseName = packageBaseName(name, moduleConfig.version.orElse(coordinates.map(_.version)))
        os.remove.all(ctx.out)
        val dir = ctx.out / baseName
        val lib = libLayout(jars, runClasspath)
        lib.foreach((jar, fileName) => os.copy(jar, dir / "lib" / fileName, createFolders = true))
        val bin = dir / "bin"
        val launchers = (name -> mainClass) +: moduleConfig.extraLaunchers
        val duplicates = launchers.groupBy(_._1).collect { case (n, ls) if ls.size > 1 => n }
        if duplicates.nonEmpty then
          throw RuntimeException(s"Launcher names must be unique, used more than once: ${duplicates.mkString(", ")}")
        runtime.foreach(jre => os.copy(jre, dir / "jre", copyAttributes = true))
        val moduleRoot = ctx.projectRoot / os.RelPath(ctx.module.root)
        moduleConfig.mappings.foreach { (source, target) =>
          val from = moduleRoot / os.RelPath(source)
          if !os.exists(from) then throw RuntimeException(s"Mapped file $from does not exist")
          privateFiles(from).foreach { file =>
            ctx.log.warn(s"$file is private to its owner here, but everyone can read it in the package")
          }
          os.copy(from, dir / os.RelPath(target), createFolders = true, replaceExisting = true)
        }
        checkExtraClasspath(dir, moduleConfig.extraClasspath)
        launchers.foreach { (launcher, launcherMainClass) =>
          val spec = LauncherSpec(launcherMainClass, lib.map(_._2), moduleConfig.jvmOptions, Launchers.optsVariable(name),
            moduleConfig.launcherEnv, moduleConfig.extraClasspath)
          os.write(bin / launcher, Launchers.unix(spec), createFolders = true, perms = "rwxr-xr-x")
          os.write(bin / s"$launcher.bat", Launchers.windows(spec))
        }
        ctx.log.info(s"Staged $mainClass with ${lib.size} JAR(s) in ${dir.relativeTo(ctx.projectRoot)}")
        dir
      }

  /** Builds a `.deb` package of the staged application. */
  def debianTask(
      config: Packager.PackagerPluginConfig,
      configTask: TaskRef[String],
      stage: PluginTask[os.Path],
      core: CoreTasks
  ): PluginTask[os.Path] =
    TaskBuilder[os.Path]("debianPackage")
      .withDescription("Package the staged application as a .deb, optionally installed as a systemd service")
      .withCategory(Category)
      .withSupportedModuleTypes(ModuleTypes)
      .dependsOn(stage)
      .dependsOn(core.publishCoordinates)
      .dependsOn(configTask)
      .build { ctx =>
        val (stagedDir, coordinates, _) = ctx.depResults
        val moduleConfig = PackagerConfigNormalizer.normalize(ctx.module.id, config)
        val debian = moduleConfig.debian
        val name = Debian.packageName(moduleConfig.name.getOrElse(ctx.module.id))
        val moduleVersion = moduleConfig.version.orElse(coordinates.map(_.version)).getOrElse(
          throw RuntimeException(s"A .deb package needs a version: set version in the packager config of ${ctx.module.id}")
        )
        val version = Debian.debianVersion(moduleVersion)
        val hasRuntime = os.exists(stagedDir / "jre")
        val onLinux = System.getProperty("os.name").toLowerCase.startsWith("linux")
        val includeRuntime = hasRuntime && onLinux
        if hasRuntime && !onLinux then
          ctx.log.warn("The bundled runtime is left out of the .deb package: it was made for this OS, not for Linux")
        val settings = DebianSettings(
          packageName = name,
          version = version,
          architecture = if includeRuntime then Debian.hostArchitecture else "all",
          maintainer = debian.maintainer.getOrElse(
            throw RuntimeException(
              s"A .deb package needs a maintainer: set debianMaintainer in the packager config of ${ctx.module.id}"
            )
          ),
          summary = debian.summary.getOrElse(name),
          description = debian.description,
          depends = debian.depends.getOrElse(if includeRuntime then Seq.empty else Seq("java17-runtime-headless")),
          section = debian.section,
          serverApp = debian.serverApp,
          user = debian.serverUser.getOrElse(name),
          launcher = moduleConfig.name.getOrElse(ctx.module.id)
        )
        os.remove.all(ctx.out)
        val entries = Debian.entries(stagedDir, settings, includeRuntime, ctx.out / "generated")
        val deb = Debian.write(settings, entries, ctx.out / s"${name}_${version}_${settings.architecture}.deb")
        ctx.log.info(s"Packaged ${deb.relativeTo(ctx.projectRoot)}")
        deb
      }

  /** Makes an app image or a native installer with `jpackage`, for the OS Deder runs on. */
  def jpackageTask(
      config: Packager.PackagerPluginConfig,
      configTask: TaskRef[String],
      moduleJars: PluginTask[Seq[os.Path]],
      jlink: PluginTask[Option[os.Path]],
      core: CoreTasks
  ): PluginTask[os.Path] =
    TaskBuilder[os.Path]("jpackage")
      .withDescription("Make an app image or a native installer (deb, rpm, dmg, pkg, exe, msi) with jpackage")
      .withCategory(Category)
      .withSupportedModuleTypes(ModuleTypes)
      .dependsOn(moduleJars)
      .dependsOn(core.runClasspath)
      .dependsOn(core.mainClass)
      .dependsOn(core.publishCoordinates)
      .dependsOn(core.javaHome)
      .dependsOn(jlink)
      .dependsOn(configTask)
      .build { ctx =>
        val (jars, runClasspath, discoveredMainClass, coordinates, javaHome, runtime, _) = ctx.depResults
        val moduleConfig = PackagerConfigNormalizer.normalize(ctx.module.id, config)
        val jpackage = moduleConfig.jpackage
        val name = moduleConfig.name.getOrElse(ctx.module.id)
        val hostOs = Jpackage.hostOs
        os.remove.all(ctx.out)
        val input = ctx.out / "input"
        val lib = libLayout(jars, runClasspath).zipWithIndex.map { case ((jar, fileName), i) =>
          val target = input / Jpackage.inputName(i, fileName)
          os.copy(jar, target, createFolders = true)
          target
        }
        val launchers = moduleConfig.extraLaunchers.map { (launcher, mainClass) =>
          val props = ctx.out / "launchers" / s"$launcher.properties"
          os.write(props, s"main-class=${mainClass.replace("\\", "\\\\")}\n", createFolders = true)
          launcher -> props
        }
        val settings = Jpackage.Settings(
          packageType = jpackage.packageType(hostOs),
          name = name,
          mainJar = lib.head.last,
          mainClass = resolveMainClass(ctx.module.id, moduleConfig, discoveredMainClass),
          appVersion = jpackage.appVersion.orElse(
            moduleConfig.version.orElse(coordinates.map(_.version)).flatMap(Jpackage.appVersion)
          ),
          jvmOptions = moduleConfig.jvmOptions,
          runtimeImage = runtime,
          extraLaunchers = launchers,
          options = jpackage.optionsFor(hostOs)
        )
        val dest = ctx.out / "dist"
        os.makeDir.all(dest)
        ctx.log.info(s"Running jpackage: ${settings.packageType} on $hostOs")
        val made = Jpackage.run(Jlink.jdkHome(javaHome), settings, input, dest,
          cwd = ctx.projectRoot / os.RelPath(ctx.module.root))
        ctx.log.info(s"Packaged ${made.relativeTo(ctx.projectRoot)}")
        made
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
        os.remove.all(ctx.out) // it can have an archive of another version
        os.makeDir.all(ctx.out)
        val archive = write(dir, dir.last, ctx.out / s"${dir.last}.$ext")
        ctx.log.info(s"Packaged ${archive.relativeTo(ctx.projectRoot)}")
        archive
      }

  private def resolveMainClass(moduleId: String, config: ResolvedPackagerConfig, discovered: Option[String]): String =
    config.mainClass.orElse(discovered).getOrElse(
      throw RuntimeException(s"Module $moduleId has no main class: set mainClass on the module or in the packager config")
    )

  /** Files that only their owner can access, e.g. ones with secrets. Packages give every file the usual permissions, as
    * the application often runs as another user than the one who owns the installed files.
    */
  private[packager] def privateFiles(path: os.Path): Seq[os.Path] =
    if scala.util.Properties.isWin then Seq.empty
    else
      os.walk(path, includeTarget = true).filter { file =>
        os.isFile(file) && (os.perms(file).toInt() & 0x3f) == 0 // no permissions for the group and others
      }

  private[packager] def packageBaseName(name: String, version: Option[String]): String =
    version.fold(name)(v => s"$name-$v")

  /** Paths of `extraClasspath` must be in the package: a typo would otherwise go unnoticed. */
  private[packager] def checkExtraClasspath(dir: os.Path, entries: Seq[String]): Unit =
    entries.foreach { entry =>
      val path = entry.stripSuffix("/*")
      if path.split('/').exists(s => s == "." || s == "..") then
        throw RuntimeException(s"extraClasspath entry $entry must be a path inside the package, without . or ..")
      if !os.exists(dir / os.RelPath(path)) then
        throw RuntimeException(s"extraClasspath entry $entry is not in the package: add it with mappings")
    }

  /** JARs to copy into `lib/` with their file names, in classpath order: the module JARs, then the dependency JARs
    * of the runtime classpath. Classes and resource directories on the runtime classpath are already in the module
    * JARs. JARs whose file names collide get the names of the directories above them, e.g. the group in the coursier
    * cache (`org/typelevel/cats-core/2.0/cats-core-2.0.jar` becomes `org.typelevel-cats-core-2.0.jar`), so no JAR
    * overwrites another.
    */
  private[packager] def libLayout(moduleJars: Seq[os.Path], runClasspath: Seq[os.Path]): Seq[(os.Path, String)] = {
    val dependencyJars = runClasspath.filter(p => p.ext == "jar" && !os.isDir(p))
    val jars = (moduleJars ++ dependencyJars).distinct
    val colliding = jars.groupBy(_.last).values.filter(_.size > 1).flatMap(disambiguate).toMap
    val named = jars.map(jar => jar -> colliding.getOrElse(jar, jar.last))
    // a qualified name could still equal another JAR's plain name: fall back to a hash of the path
    val counts = named.groupBy(_._2).view.mapValues(_.size).toMap
    named.map((jar, name) => jar -> (if counts(name) > 1 then f"${jar.toString.hashCode}%08x-${jar.last}" else name))
  }

  /** Names for JARs with the same file name: the fewest directories above them that tell them apart, joined with `.`.
    * In a Maven layout (`<artifact>/<version>/<artifact>-<version>*.jar`, as in the coursier cache) the artifact and
    * version directories are left out, as the file name has them, so the names start from the group.
    */
  private def disambiguate(jars: Seq[os.Path]): Seq[(os.Path, String)] = {
    def qualifiers(jar: os.Path) = {
      val dirs = jar.segments.toSeq.init
      val mavenLayout = dirs.size >= 2 && jar.last.startsWith(s"${dirs(dirs.size - 2)}-${dirs.last}")
      (if mavenLayout then dirs.dropRight(2) else dirs).map(_.replaceAll("[^A-Za-z0-9._-]", "_"))
    }
    val maxDepth = jars.map(qualifiers(_).size).max
    (1 to maxDepth).iterator
      .map(depth => jars.map(jar => jar -> s"${qualifiers(jar).takeRight(depth).mkString(".")}-${jar.last}"))
      .find(names => names.map(_._2).distinct.size == jars.size)
      .getOrElse(jars.map(jar => jar -> f"${jar.toString.hashCode}%08x-${jar.last}"))
  }
}
