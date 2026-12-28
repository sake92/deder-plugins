package ba.sake.deder.javaformat

import java.nio.file.FileSystems
import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugins.Javaformat

/** A formatter with a command line. Palantir's is a fork of Google's, with the same options and output. */
private[javaformat] enum Formatter(val artifact: String, val mainClass: String, val defaultVersion: String) {
  // Keep the versions equal to those in the root deder.pkl, which the tests run
  case Google
      extends Formatter(
        "com.google.googlejavaformat:google-java-format",
        "com.google.googlejavaformat.java.Main",
        "2.0.0"
      )
  case Palantir
      extends Formatter(
        "com.palantir.javaformat:palantir-java-format",
        "com.palantir.javaformat.java.Main",
        "2.103.0"
      )
}

/** The plugin config of one module.
  * @param options
  *   command line options of the formatter, including the one for the style
  */
private[javaformat] case class JavaFormatSettings(
    enabled: Boolean,
    formatter: Formatter,
    version: String,
    options: Seq[String],
    excludes: Seq[String]
) {

  def dependency: String = s"${formatter.artifact}:$version"

  /** The Java files among a module's source files, without the excluded ones. */
  def select(sourceFiles: Seq[os.Path], moduleRoot: os.Path): Seq[os.Path] = {
    val matchers = excludes.map(glob => FileSystems.getDefault.getPathMatcher(s"glob:$glob"))
    def isExcluded(file: os.Path) =
      file.startsWith(moduleRoot) && matchers.exists(_.matches(file.relativeTo(moduleRoot).toNIO))
    sourceFiles.filter(f => f.ext == "java" && os.isFile(f) && !isExcluded(f)).distinct.sortBy(_.toString)
  }
}

private[javaformat] object JavaFormatSettings {

  /** Options that the plugin sets itself, or that would make it format something else. */
  private val reservedOptions = Set(
    "replace",
    "i",
    "r",
    "dry-run",
    "n",
    "set-exit-if-changed",
    "lines",
    "line",
    "offset",
    "length",
    "character-ranges",
    "character-range",
    "output-replacements",
    "assume-filename",
    "help",
    "h",
    "version",
    "v",
    "google-style",
    "aosp",
    "a",
    "palantir",
    "style"
  )

  /** The settings of a module. Pkl has already merged `defaults` into the entries of `modules`.
    * @throws IllegalArgumentException
    *   for an option that the plugin does not allow
    */
  def resolve(moduleId: String, config: Javaformat.JavaFormatPluginConfig): JavaFormatSettings = {
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)
    val options = module.options.asScala.toSeq.map(_.trim).filter(_.nonEmpty)
    options.foreach { option =>
      val name = option.dropWhile(_ == '-').takeWhile(_ != '=')
      if !option.startsWith("-") || name.isEmpty || reservedOptions.contains(name) then
        throw IllegalArgumentException(s"java-format plugin config for module $moduleId: options can't have '$option'")
    }
    val (formatter, styleOptions) = module.style match {
      case Javaformat.Style.GOOGLE   => (Formatter.Google, Seq.empty)
      case Javaformat.Style.AOSP     => (Formatter.Google, Seq("--aosp"))
      case Javaformat.Style.PALANTIR => (Formatter.Palantir, Seq("--palantir"))
    }
    JavaFormatSettings(
      enabled = module.enabled,
      formatter = formatter,
      version = Option(module.formatterVersion).map(_.trim).filter(_.nonEmpty).getOrElse(formatter.defaultVersion),
      options = styleOptions ++ Option.when(module.importsOnly)("--fix-imports-only") ++ options,
      excludes = module.excludes.asScala.toSeq
    )
  }
}
