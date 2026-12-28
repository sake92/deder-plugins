package ba.sake.deder.flyway

import ba.sake.deder.plugins.Flyway
import scala.jdk.CollectionConverters.*

final case class ResolvedFlywayConfig(
    enabled: Boolean,
    url: String,
    user: String,
    password: String,
    locations: Seq[String],
    schemas: Seq[String],
    jdbcDeps: Seq[String],
    cleanDisabled: Boolean
)

object FlywayConfigNormalizer {

  def normalize(moduleId: String, config: Flyway.FlywayPluginConfig): ResolvedFlywayConfig = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)
    def list(values: java.util.List[String]): Seq[String] =
      values.asScala.toSeq.map(_.trim).filter(_.nonEmpty)

    ResolvedFlywayConfig(
      enabled = module.enabled,
      url = module.url.trim,
      user = module.user,
      password = module.password,
      locations = list(module.locations),
      schemas = list(module.schemas),
      jdbcDeps = list(module.jdbcDeps),
      cleanDisabled = module.cleanDisabled
    )
  }
}
