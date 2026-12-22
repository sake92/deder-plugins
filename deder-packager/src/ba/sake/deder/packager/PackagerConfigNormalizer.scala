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

final case class ResolvedPackagerConfig(
    name: Option[String],
    version: Option[String],
    mainClass: Option[String],
    jvmOptions: Seq[String],
    mappings: Seq[(String, String)],
    jlink: ResolvedJlinkConfig,
    docker: ResolvedDockerConfig
)

object PackagerConfigNormalizer {

  def normalize(moduleId: String, config: Packager.PackagerPluginConfig): ResolvedPackagerConfig = {
    val defaults = config.defaults
    val module = Option(config.modules.get(moduleId))
    def pick[A](f: Packager.ModuleOverride => A | Null, default: A | Null): Option[A] =
      module.flatMap(m => Option(f(m))).orElse(Option(default)).map(_.asInstanceOf[A])
    def list[A](f: Packager.ModuleOverride => java.util.List[A] | Null, default: java.util.List[A]): Seq[A] =
      pick(f, default).map(_.asScala.toSeq).getOrElse(Seq.empty)
    def map(
        f: Packager.ModuleOverride => java.util.Map[String, String] | Null,
        default: java.util.Map[String, String]
    ): Map[String, String] = pick(f, default).map(_.asScala.toMap).getOrElse(Map.empty)

    ResolvedPackagerConfig(
      name = pick(_.name, defaults.name),
      version = pick(_.version, defaults.version),
      mainClass = pick(_.mainClass, defaults.mainClass),
      jvmOptions = list(_.jvmOptions, defaults.jvmOptions),
      mappings = map(_.mappings, defaults.mappings).toSeq.sortBy(_._2),
      jlink = ResolvedJlinkConfig(
        enabled = pick(_.jlink, java.lang.Boolean.valueOf(defaults.jlink)).get.booleanValue,
        modules = list(_.jlinkModules, defaults.jlinkModules),
        options = list(_.jlinkOptions, defaults.jlinkOptions)
      ),
      docker = ResolvedDockerConfig(
        baseImage = pick(_.dockerBaseImage, defaults.dockerBaseImage).get,
        entrypoint = pick(_.dockerEntrypoint, defaults.dockerEntrypoint).get.toString,
        repository = pick(_.dockerRepository, defaults.dockerRepository),
        tags = list(_.dockerTags, defaults.dockerTags),
        platforms = list(_.dockerPlatforms, defaults.dockerPlatforms),
        ports = list[java.lang.Integer](_.dockerPorts, defaults.dockerPorts).map(_.intValue),
        volumes = list(_.dockerVolumes, defaults.dockerVolumes),
        cmd = list(_.dockerCmd, defaults.dockerCmd),
        env = map(_.dockerEnv, defaults.dockerEnv),
        labels = map(_.dockerLabels, defaults.dockerLabels),
        user = pick(_.dockerUser, defaults.dockerUser),
        allowInsecureRegistries = pick(
          _.dockerAllowInsecureRegistries,
          java.lang.Boolean.valueOf(defaults.dockerAllowInsecureRegistries)
        ).get.booleanValue
      )
    )
  }
}
