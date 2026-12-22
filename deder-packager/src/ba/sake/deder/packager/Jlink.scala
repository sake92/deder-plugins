package ba.sake.deder.packager

import java.security.MessageDigest

/** A Java runtime with only the modules the application needs, made with `jdeps` and `jlink`. It is for the OS and
  * architecture of the JDK that makes it.
  */
object Jlink {

  /** The JDK to use: the module's `javaHome`, or the one running Deder. */
  def jdkHome(javaHome: Option[os.Path]): os.Path =
    javaHome.getOrElse(os.Path(System.getProperty("java.home")))

  /** Feature version of the JDK, e.g. 21, from its `release` file. */
  def featureVersion(jdk: os.Path): Int = {
    val release = jdk / "release"
    if !os.exists(release) then throw RuntimeException(s"$jdk is not a JDK: it has no release file")
    parseFeatureVersion(os.read(release))
      .getOrElse(throw RuntimeException(s"Could not read JAVA_VERSION from $release"))
  }

  private[packager] def parseFeatureVersion(release: String): Option[Int] =
    release.linesIterator.collectFirst {
      case line if line.startsWith("JAVA_VERSION=") =>
        line.stripPrefix("JAVA_VERSION=").stripPrefix("\"").takeWhile(_.isDigit)
    }.flatMap(_.toIntOption)

  private def tool(jdk: os.Path, name: String): os.Path = {
    val candidates = Seq(jdk / "bin" / name, jdk / "bin" / s"$name.exe")
    candidates.find(os.exists(_)).getOrElse(
      throw RuntimeException(s"$jdk has no $name: jlink needs a JDK, not a JRE (set javaHome on the module)")
    )
  }

  /** Modules the JARs use, found by `jdeps`. */
  def requiredModules(jdk: os.Path, jars: Seq[os.Path]): Seq[String] = {
    val classpath = jars.mkString(java.io.File.pathSeparator)
    val command = Seq(tool(jdk, "jdeps").toString, "--print-module-deps", "--ignore-missing-deps", "-q",
      "--multi-release", featureVersion(jdk).toString, "--class-path", classpath) ++ jars.map(_.toString)
    val result = os.proc(command).call(check = false, mergeErrIntoOut = true)
    if result.exitCode != 0 then
      throw RuntimeException(
        s"jdeps could not find the modules the application needs (list them in jlinkModules):\n${result.out.text()}"
      )
    parseModules(result.out.text())
  }

  private[packager] def parseModules(jdepsOutput: String): Seq[String] =
    jdepsOutput.linesIterator.map(_.trim).filter(_.nonEmpty).toSeq.lastOption.toSeq
      .flatMap(_.split(",").map(_.trim).filter(_.nonEmpty))

  /** Identifies a runtime: when it is unchanged, the runtime made last time is reused. */
  def cacheKey(jdk: os.Path, jars: Seq[os.Path], extraModules: Seq[String], options: Seq[String]): String = {
    val digest = MessageDigest.getInstance("SHA-256")
    def add(s: String): Unit = digest.update((s + "\n").getBytes("UTF-8"))
    add(jdk.toString)
    add(os.read(jdk / "release"))
    extraModules.foreach(add)
    add("--")
    options.foreach(add)
    add("--")
    jars.foreach(jar => add(s"$jar ${os.size(jar)} ${os.mtime(jar)}"))
    digest.digest().map(b => f"$b%02x").mkString
  }

  /** Makes the runtime in `output`, which must not exist. */
  def link(jdk: os.Path, modules: Seq[String], options: Seq[String], output: os.Path): Unit = {
    val command = Seq(tool(jdk, "jlink").toString, "--add-modules", modules.mkString(","), "--output",
      output.toString) ++ options
    val result = os.proc(command).call(check = false, mergeErrIntoOut = true)
    if result.exitCode != 0 then throw RuntimeException(s"jlink failed:\n${result.out.text()}")
  }
}
