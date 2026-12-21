package ba.sake.deder.packager

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugins.Packager

final case class ResolvedPackagerConfig(
    name: Option[String],
    version: Option[String],
    mainClass: Option[String],
    jvmOptions: Seq[String],
    mappings: Seq[(String, String)]
)

object PackagerConfigNormalizer {

  def normalize(moduleId: String, config: Packager.PackagerPluginConfig): ResolvedPackagerConfig = {
    val defaults = config.defaults
    val module = Option(config.modules.get(moduleId))
    def pick[A](f: Packager.ModuleOverride => A | Null, default: A | Null): Option[A] =
      module.flatMap(m => Option(f(m))).orElse(Option(default)).map(_.asInstanceOf[A])

    ResolvedPackagerConfig(
      name = pick(_.name, defaults.name),
      version = pick(_.version, defaults.version),
      mainClass = pick(_.mainClass, defaults.mainClass),
      jvmOptions = pick(_.jvmOptions, defaults.jvmOptions).map(_.asScala.toSeq).getOrElse(Seq.empty),
      mappings = pick(_.mappings, defaults.mappings).map(_.asScala.toSeq.sortBy(_._2)).getOrElse(Seq.empty)
    )
  }
}
