package ba.sake.deder.squery

import ba.sake.deder.plugins.Squery
import scala.jdk.CollectionConverters.*

final case class SqueryConfig(
    enabled: Boolean,
    jdbcUrl: String,
    jdbcDeps: Seq[String],
    schemaMappings: Seq[(String, String)],
    colNameIdentifierMapper: String,
    typeNameMapper: String,
    rowTypeSuffix: String,
    daoTypeSuffix: String,
    typeMappingRules: Seq[String],
    includeTables: Seq[String],
    excludeTables: Seq[String],
    newtypes: String,
    squeryVersion: String
)

object SqueryConfigNormalizer {
  def normalize(moduleId: String, config: Squery.SqueryPluginConfig): SqueryConfig = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)

    SqueryConfig(
      enabled = module.enabled,
      jdbcUrl = module.jdbcUrl,
      jdbcDeps = module.jdbcDeps.asScala.toSeq,
      schemaMappings = module.schemaMappings.asScala.toSeq,
      colNameIdentifierMapper = module.colNameIdentifierMapper,
      typeNameMapper = module.typeNameMapper,
      rowTypeSuffix = module.rowTypeSuffix,
      daoTypeSuffix = module.daoTypeSuffix,
      typeMappingRules = module.typeMappingRules.asScala.toSeq,
      includeTables = module.includeTables.asScala.toSeq,
      excludeTables = module.excludeTables.asScala.toSeq,
      newtypes = module.newtypes,
      squeryVersion = module.squeryVersion
    )
  }
}
