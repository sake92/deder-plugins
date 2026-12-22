package ba.sake.deder.packager

import scala.jdk.CollectionConverters.*
import com.google.cloud.tools.jib.api.{
  Containerizer,
  DockerDaemonImage,
  ImageReference,
  Jib,
  LogEvent,
  RegistryImage,
  TarImage
}
import com.google.cloud.tools.jib.api.buildplan.{AbsoluteUnixPath, FileEntriesLayer, FilePermissions, Platform, Port}
import com.google.cloud.tools.jib.frontend.CredentialRetrieverFactory

/** Container images of a staged package, built with Jib: no Docker daemon is needed, except to load the image into
  * one.
  */
object DockerImage {

  enum Target {
    case Tar(file: os.Path)
    case Daemon
    case Registry
  }

  /** A layer of the image: files of the staged package, with their path in the image. */
  final case class Layer(name: String, files: Seq[(os.Path, String)])

  /** Where the package goes in the image. */
  def appDir(packageName: String): String = s"/opt/$packageName"

  /** Layers, from the one that changes least: dependency JARs, the module JARs, then the rest (launchers and extra
    * files). An unchanged layer is not pushed again.
    */
  def layers(stagedDir: os.Path, moduleJarNames: Set[String], appDir: String): Seq[Layer] = {
    // the bundled runtime is for the OS that made it; the image uses the base image's Java
    val files = os.walk(stagedDir, skip = _ == stagedDir / "jre").filter(os.isFile(_)).sorted
    def inImage(file: os.Path) = (appDir +: file.relativeTo(stagedDir).segments).mkString("/")
    val (jars, rest) = files.partition(f => f.relativeTo(stagedDir).segments.headOption.contains("lib"))
    val (moduleJars, dependencyJars) = jars.partition(f => moduleJarNames(f.last))
    Seq(
      Layer("dependencies", dependencyJars.map(f => f -> inImage(f))),
      Layer("modules", moduleJars.map(f => f -> inImage(f))),
      Layer("application", rest.map(f => f -> inImage(f)))
    ).filter(_.files.nonEmpty)
  }

  /** Image tags: the configured ones, or the version (if there is one) and "latest". */
  def tags(configured: Seq[String], version: Option[String]): Seq[String] =
    if configured.nonEmpty then configured else version.toSeq :+ "latest"

  /** Builds the image and returns its references, `repository:tag`. */
  def build(
      stagedDir: os.Path,
      moduleJarNames: Set[String],
      packageName: String,
      config: ResolvedDockerConfig,
      version: Option[String],
      target: Target,
      log: String => Unit
  ): Seq[String] = {
    // Jib checks for updates of itself over the network, which has no use inside a build tool's plugin.
    System.setProperty("jib.disableUpdateChecks", "true")
    val repository = config.repository.getOrElse(packageName)
    val imageTags = tags(config.tags, version)
    val primary = ImageReference.parse(s"$repository:${imageTags.head}")
    val dir = appDir(packageName)
    val Array(os_, architecture) = config.platform.split("/")

    val builder = Jib
      .from(withCredentials(RegistryImage.named(config.baseImage), ImageReference.parse(config.baseImage), log))
      .setPlatforms(Set(Platform(architecture, os_)).asJava)
      .setEntrypoint(s"$dir/bin/$packageName")
      .setWorkingDirectory(AbsoluteUnixPath.get(dir))
      .setExposedPorts(config.ports.map(Port.tcp).toSet.asJava)
      .setEnvironment(config.env.asJava)
      .setLabels(config.labels.asJava)
    config.user.foreach(builder.setUser)
    layers(stagedDir, moduleJarNames, dir).foreach { layer =>
      val entries = FileEntriesLayer.builder().setName(layer.name)
      layer.files.foreach { (file, path) =>
        val permissions = if Archives.isExecutable(file) then "755" else "644"
        entries.addEntry(file.toNIO, AbsoluteUnixPath.get(path), FilePermissions.fromOctalString(permissions))
      }
      builder.addFileEntriesLayer(entries.build())
    }

    val containerizer = target match {
      case Target.Tar(file) => Containerizer.to(TarImage.at(file.toNIO).named(primary))
      case Target.Daemon    => Containerizer.to(DockerDaemonImage.named(primary))
      case Target.Registry  => Containerizer.to(withCredentials(RegistryImage.named(primary), primary, log))
    }
    imageTags.tail.foreach(containerizer.withAdditionalTag)
    containerizer.setToolName("deder-packager")
    containerizer.setAllowInsecureRegistries(config.allowInsecureRegistries)
    containerizer.addEventHandler(classOf[LogEvent], (event: LogEvent) => logEvent(event, log))
    builder.containerize(containerizer)
    imageTags.map(tag => s"$repository:$tag")
  }

  /** Credentials from `docker login` (the Docker config and its credential helpers) and the well-known helpers. */
  private def withCredentials(image: RegistryImage, reference: ImageReference, log: String => Unit): RegistryImage = {
    val credentials = CredentialRetrieverFactory.forImage(reference, event => logEvent(event, log))
    image
      .addCredentialRetriever(credentials.dockerConfig())
      .addCredentialRetriever(credentials.wellKnownCredentialHelpers())
  }

  private def logEvent(event: LogEvent, log: String => Unit): Unit =
    event.getLevel match {
      case LogEvent.Level.ERROR | LogEvent.Level.WARN | LogEvent.Level.LIFECYCLE => log(event.getMessage)
      case _                                                                   => ()
    }
}
