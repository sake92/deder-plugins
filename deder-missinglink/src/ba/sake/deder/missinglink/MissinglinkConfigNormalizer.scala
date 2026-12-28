package ba.sake.deder.missinglink

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugins.Missinglink

final case class PackageFilterSpec(name: String, subpackages: Boolean) {
  def matches(packageName: String): Boolean =
    packageName == name || (subpackages && packageName.startsWith(s"$name."))
}

final case class DependencyFilterSpec(organization: String, name: String) {

  /** Matches a classpath entry by its Maven repository layout, e.g. `.../com/google/guava/guava/33.0/guava.jar`. */
  def matches(path: os.Path): Boolean = {
    val normalized = path.toString.replace('\\', '/')
    normalized.contains(s"/${organization.replace('.', '/')}/$name")
  }
}

final case class ResolvedMissinglinkConfig(
    enabled: Boolean,
    failOnConflicts: Boolean,
    scanDependencies: Boolean,
    ignoreSourcePackages: Seq[PackageFilterSpec],
    targetSourcePackages: Seq[PackageFilterSpec],
    ignoreDestinationPackages: Seq[PackageFilterSpec],
    targetDestinationPackages: Seq[PackageFilterSpec],
    excludedDependencies: Seq[DependencyFilterSpec]
) {

  /** Errors for settings that cannot be combined. */
  def validationErrors(moduleId: String): Seq[String] = {
    val where = if moduleId.isEmpty then "defaults" else s"module $moduleId"
    Seq(
      Option.when(ignoreSourcePackages.nonEmpty && targetSourcePackages.nonEmpty)(
        s"ignoreSourcePackages and targetSourcePackages cannot both be set ($where)"
      ),
      Option.when(ignoreDestinationPackages.nonEmpty && targetDestinationPackages.nonEmpty)(
        s"ignoreDestinationPackages and targetDestinationPackages cannot both be set ($where)"
      )
    ).flatten
  }
}

object MissinglinkConfigNormalizer {

  def normalize(moduleId: String, config: Missinglink.MissinglinkPluginConfig): ResolvedMissinglinkConfig = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)

    ResolvedMissinglinkConfig(
      enabled = module.enabled,
      failOnConflicts = module.failOnConflicts,
      scanDependencies = module.scanDependencies,
      ignoreSourcePackages = packages(module.ignoreSourcePackages),
      targetSourcePackages = packages(module.targetSourcePackages),
      ignoreDestinationPackages = packages(module.ignoreDestinationPackages),
      targetDestinationPackages = packages(module.targetDestinationPackages),
      excludedDependencies =
        module.excludedDependencies.asScala.toSeq.map(d => DependencyFilterSpec(d.organization, d.name))
    )
  }

  private def packages(list: java.util.List[Missinglink.PackageFilter]): Seq[PackageFilterSpec] =
    list.asScala.toSeq.map(p => PackageFilterSpec(p.name, p.subpackages))
}
