package ba.sake.deder.packager

/** Native installers and app images made with the JDK's `jpackage`. It makes them only for the OS it runs on. */
object Jpackage {

  /** The OS keys of `jpackageTypes` and `jpackageOsOptions`. */
  def hostOs: String = osKey(System.getProperty("os.name"))

  private[packager] def osKey(osName: String): String = {
    val name = osName.toLowerCase
    if name.startsWith("mac") || name.startsWith("darwin") then "macos"
    else if name.startsWith("windows") then "windows"
    else "linux"
  }

  /** The numeric start of a version, e.g. "1.2.3" of "1.2.3-SNAPSHOT": jpackage takes only numbers and dots. */
  private[packager] def appVersion(version: String): Option[String] =
    "^[0-9]+(\\.[0-9]+)*".r.findFirstIn(version)

  /** File name of a JAR in the input directory: numbered, so the classpath keeps its order, as jpackage lists the
    * input directory's JARs by name.
    */
  private[packager] def inputName(index: Int, fileName: String): String = f"${index + 1}%03d-$fileName"

  final case class Settings(
      packageType: String,
      name: String,
      mainJar: String,
      mainClass: String,
      appVersion: Option[String],
      jvmOptions: Seq[String],
      runtimeImage: Option[os.Path],
      extraLaunchers: Seq[(String, os.Path)],
      options: Seq[String]
  )

  /** Arguments of `jpackage`. The configured options win: the app version and runtime image are left out when they
    * set them.
    */
  private[packager] def arguments(settings: Settings, input: os.Path, dest: os.Path): Seq[String] = {
    def unlessSet(option: String)(args: => Seq[String]) =
      if settings.options.contains(option) then Seq.empty else args
    Seq("--type", settings.packageType, "--name", settings.name, "--input", input.toString, "--main-jar",
      settings.mainJar, "--main-class", settings.mainClass, "--dest", dest.toString) ++
      unlessSet("--app-version")(settings.appVersion.toSeq.flatMap(v => Seq("--app-version", v))) ++
      unlessSet("--runtime-image")(settings.runtimeImage.toSeq.flatMap(r => Seq("--runtime-image", r.toString))) ++
      settings.jvmOptions.flatMap(o => Seq("--java-options", o)) ++
      settings.extraLaunchers.flatMap((n, props) => Seq("--add-launcher", s"$n=$props")) ++
      settings.options
  }

  /** Runs `jpackage` in `cwd` (where relative paths in the options start) and returns what it made in `dest`. */
  def run(jdk: os.Path, settings: Settings, input: os.Path, dest: os.Path, cwd: os.Path): os.Path = {
    val tool = Seq(jdk / "bin" / "jpackage", jdk / "bin" / "jpackage.exe").find(os.exists(_)).getOrElse(
      throw RuntimeException(
        s"$jdk has no jpackage: it needs a JDK 16 or newer, not a JRE (set javaHome on the module)"
      )
    )
    val result = os.proc(tool.toString +: arguments(settings, input, dest))
      .call(cwd = cwd, check = false, mergeErrIntoOut = true)
    if result.exitCode != 0 then throw RuntimeException(s"jpackage failed:\n${result.out.text()}")
    os.list(dest) match {
      case Seq(made) => made
      case other => throw RuntimeException(s"jpackage made ${other.size} files in $dest, expected one")
    }
  }
}
