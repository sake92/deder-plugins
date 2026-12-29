package ba.sake.deder.japicmp

import ba.sake.deder.plugin.ArtifactCoordinates
import ba.sake.deder.plugins.Japicmp
import scala.jdk.CollectionConverters.*

/** The plugin config of one module, from its entry in `modules`, or `defaults` if it has none. */
private[japicmp] case class JapicmpSettings(
    enabled: Boolean,
    japicmpVersion: String,
    oldVersion: Option[String],
    newVersion: Option[String],
    oldArtifacts: Seq[String],
    includes: Seq[String],
    excludes: Seq[String],
    accessModifier: String,
    onlyModified: Boolean,
    ignoreMissingClasses: Boolean,
    failOnBinaryIncompatibility: Boolean,
    failOnSourceIncompatibility: Boolean,
    failOnSemverIncompatibility: Boolean
) {

  def withArgs(args: JapicmpArgs): JapicmpSettings =
    copy(oldVersion = args.oldVersion.orElse(oldVersion), newVersion = args.newVersion.orElse(newVersion))

  /** What to compare, or why there is nothing to compare.
    * @param coordinates
    *   of the module, only if it is published
    */
  def comparison(coordinates: Option[ArtifactCoordinates]): Either[String, Comparison] = {
    def published(version: String): Option[String] = coordinates.map(c => s"${c.groupId}:${c.artifactId}:$version")
    if !enabled then Left("japicmp is disabled")
    else if oldArtifacts.isEmpty && coordinates.isEmpty then Left("the module is not published")
    else if oldArtifacts.isEmpty && oldVersion.isEmpty then
      Left("no old version, set oldVersion or pass `-- --old-version <version>`")
    else if newVersion.nonEmpty && coordinates.isEmpty then Left("newVersion is set, but the module is not published")
    else
      Right(
        Comparison(
          old = if oldArtifacts.nonEmpty then oldArtifacts else oldVersion.flatMap(published).toSeq,
          newArtifact = newVersion.flatMap(published)
        )
      )
  }
}

/** @param old
  *   dependency declarations of the old side
  * @param newArtifact
  *   dependency declaration of the new side, None for the module's current code
  */
private[japicmp] case class Comparison(old: Seq[String], newArtifact: Option[String])

private[japicmp] object JapicmpSettings {

  def resolve(moduleId: String, config: Japicmp.JapicmpPluginConfig): JapicmpSettings = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)
    JapicmpSettings(
      enabled = module.enabled,
      japicmpVersion = module.japicmpVersion,
      oldVersion = Option(module.oldVersion),
      newVersion = Option(module.newVersion),
      oldArtifacts = module.oldArtifacts.asScala.toSeq.distinct,
      includes = module.includes.asScala.toSeq.distinct,
      excludes = module.excludes.asScala.toSeq.distinct,
      accessModifier = module.accessModifier.toString,
      onlyModified = module.onlyModified,
      ignoreMissingClasses = module.ignoreMissingClasses,
      failOnBinaryIncompatibility = module.failOnBinaryIncompatibility,
      failOnSourceIncompatibility = module.failOnSourceIncompatibility,
      failOnSemverIncompatibility = module.failOnSemverIncompatibility
    )
  }
}

/** Command line arguments of the tasks, which override the config of every module. */
private[japicmp] case class JapicmpArgs(oldVersion: Option[String] = None, newVersion: Option[String] = None)

private[japicmp] object JapicmpArgs {

  private val usage = "Supported arguments: --old-version <version>, --new-version <version>"

  /** @throws IllegalArgumentException for an unknown argument or a missing value */
  def parse(args: Seq[String]): JapicmpArgs = {
    def loop(rest: List[String], parsed: JapicmpArgs): JapicmpArgs = rest match {
      case Nil                                                => parsed
      case s"--old-version=$value" :: tail if value.nonEmpty  => loop(tail, parsed.copy(oldVersion = Some(value)))
      case s"--new-version=$value" :: tail if value.nonEmpty  => loop(tail, parsed.copy(newVersion = Some(value)))
      case "--old-version" :: value :: tail if isValue(value) => loop(tail, parsed.copy(oldVersion = Some(value)))
      case "--new-version" :: value :: tail if isValue(value) => loop(tail, parsed.copy(newVersion = Some(value)))
      case (arg @ ("--old-version" | "--new-version")) :: _   =>
        throw IllegalArgumentException(s"$arg needs a version. $usage")
      case arg :: _ => throw IllegalArgumentException(s"Unknown argument '$arg'. $usage")
    }
    loop(args.toList, JapicmpArgs())
  }

  private def isValue(arg: String): Boolean = arg.nonEmpty && !arg.startsWith("--")
}
