package ba.sake.deder.packager

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugins.Packager

final case class ResolvedDockerConfig(
    baseImage: String,
    entrypoint: String,
    repository: Option[String],
    tags: Seq[String],
    platforms: Seq[String],
    ports: Seq[Int],
    volumes: Seq[String],
    cmd: Seq[String],
    env: Map[String, String],
    labels: Map[String, String],
    user: Option[String],
    allowInsecureRegistries: Boolean
)

final case class ResolvedJlinkConfig(enabled: Boolean, modules: Seq[String], options: Seq[String])

final case class ResolvedJpackageConfig(
    types: Map[String, String],
    appVersion: Option[String],
    options: Seq[String],
    osOptions: Map[String, Seq[String]]
) {

  /** What jpackage makes on `os`. */
  def packageType(os: String): String = types.getOrElse(os, "app-image")

  /** Options on `os`: those for every OS, then the OS's own. */
  def optionsFor(os: String): Seq[String] = options ++ osOptions.getOrElse(os, Seq.empty)
}

final case class ResolvedDebianConfig(
    maintainer: Option[String],
    summary: Option[String],
    description: Option[String],
    depends: Option[Seq[String]],
    section: String,
    serverApp: Boolean,
    serverUser: Option[String]
)

final case class ResolvedPackagerConfig(
    name: Option[String],
    version: Option[String],
    mainClass: Option[String],
    jvmOptions: Seq[String],
    mappings: Seq[(String, String)],
    extraClasspath: Seq[String],
    extraLaunchers: Seq[(String, String)],
    launcherEnv: Seq[(String, String)],
    jlink: ResolvedJlinkConfig,
    jpackage: ResolvedJpackageConfig,
    debian: ResolvedDebianConfig,
    docker: ResolvedDockerConfig
)

object PackagerConfigNormalizer {

  /** The settings of a module. Pkl has already merged `defaults` into the entries of `modules`. */
  def normalize(moduleId: String, config: Packager.PackagerPluginConfig): ResolvedPackagerConfig = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)

    ResolvedPackagerConfig(
      name = Option(module.name),
      version = Option(module.version),
      mainClass = Option(module.mainClass),
      jvmOptions = module.jvmOptions.asScala.toSeq,
      mappings = module.mappings.asScala.toSeq.sortBy(_._2),
      extraClasspath = module.extraClasspath.asScala.toSeq,
      extraLaunchers = module.extraLaunchers.asScala.toSeq.sortBy(_._1),
      launcherEnv = module.launcherEnv.asScala.toSeq.sortBy(_._1),
      jlink = ResolvedJlinkConfig(
        enabled = module.jlink,
        modules = module.jlinkModules.asScala.toSeq,
        options = module.jlinkOptions.asScala.toSeq
      ),
      jpackage = ResolvedJpackageConfig(
        types = module.jpackageTypes.asScala.toMap.map((os, t) => os.toString -> t.toString),
        appVersion = Option(module.jpackageAppVersion),
        options = module.jpackageOptions.asScala.toSeq,
        osOptions = module.jpackageOsOptions.asScala.toMap.map((os, opts) => os.toString -> opts.asScala.toSeq)
      ),
      debian = ResolvedDebianConfig(
        maintainer = Option(module.debianMaintainer),
        summary = Option(module.debianSummary),
        description = Option(module.debianDescription),
        depends = Option(module.debianDepends).map(_.asScala.toSeq),
        section = module.debianSection,
        serverApp = module.serverApp,
        serverUser = Option(module.serverUser)
      ),
      docker = ResolvedDockerConfig(
        baseImage = module.dockerBaseImage,
        entrypoint = module.dockerEntrypoint.toString,
        repository = Option(module.dockerRepository),
        tags = module.dockerTags.asScala.toSeq,
        platforms = module.dockerPlatforms.asScala.toSeq,
        ports = module.dockerPorts.asScala.toSeq.map(_.intValue),
        volumes = module.dockerVolumes.asScala.toSeq,
        cmd = module.dockerCmd.asScala.toSeq,
        env = module.dockerEnv.asScala.toMap,
        labels = module.dockerLabels.asScala.toMap,
        user = Option(module.dockerUser),
        allowInsecureRegistries = module.dockerAllowInsecureRegistries
      )
    )
  }
}
