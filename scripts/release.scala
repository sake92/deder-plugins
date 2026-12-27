//> using scala 3.9.0
//> using dep ba.sake::tupson:0.37.0
//> using dep com.lihaoyi::mainargs:0.7.8
//> using dep com.lihaoyi::os-lib:0.11.10

// Releases only the plugins that changed. Run from the repository root:
//
//   scala-cli scripts/release.scala -- prepare 0.11.0
//     Before tagging: sets the version of the plugins that changed since their last release, in the schema and the docs.
//     Needs the pkl CLI. Without a version, prints the options.
//
//   scala-cli scripts/release.scala -- list 0.11.0
//     In the release workflow: prints the plugins to publish.
//
// Every plugin's schema has the version of its last release, as the default of its `version`. That default decides
// which plugins a release publishes: those whose default equals the release's version. The Git tag decides the version.

import scala.util.matching.Regex
import ba.sake.tupson.{*, given}
import mainargs.{Flag, ParserForMethods, arg, main}

val root = os.Path(os.proc("git", "rev-parse", "--show-toplevel").call().out.trim())

val Version = """\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?"""
// Only the plugin class's own version: a schema can have others, e.g. the OpenAPI4s version in Openapi4sPlugin.pkl
val PluginVersion = """(class \w+ extends P\.DederPlugin \{[^{}]*?\n  version: String = ")([^"]+)(")""".r

def fail(message: String): Nothing = {
  Console.err.println(s"error: $message")
  sys.exit(1)
}

def warnShared(what: String): Unit =
  Console.err.println(
    s"warning: $what. It is shared by all plugins: use --include or --all if they need a release."
  )

def git(args: String*): String = os.proc("git", args).call(cwd = root).out.trim()

/** @param id
  *   the directory and the module id, e.g. deder-packager
  */
case class Plugin(id: String, schema: os.Path, version: String) {

  def snapshotOnly: Boolean = version.endsWith("-SNAPSHOT")

  def lastTag: String = s"v$version"

  /** What ends up in the plugin's JAR and Pkl package. Not its tests, examples or README. */
  def filesChanged: Boolean = {
    val paths = Seq("src", "resources", "pkl").map(dir => s"$id/$dir")
    git(Seq("diff", "--name-only", lastTag, "HEAD", "--") ++ paths*).nonEmpty
  }

  def setVersion(newVersion: String): Unit = {
    def replace(file: os.Path, regex: Regex)(replacement: Regex.Match => String): Unit = {
      val old = os.read(file)
      val updated = regex.replaceAllIn(old, m => Regex.quoteReplacement(replacement(m)))
      if updated != old then os.write.over(file, updated)
    }
    replace(schema, PluginVersion)(m => m.group(1) + newVersion + m.group(3))
    val pklPackage = Regex.quote(id.stripPrefix("deder-"))
    // The dependency of a plugin without a release can have a placeholder: "...play@<version>"
    val dependency = s"""(/deder-plugins/pkl/$pklPackage@)(?:$Version|<version>(?="))""".r
    os.walk(root / "docs/content").filter(_.ext == "md").foreach { doc =>
      replace(doc, dependency)(m => m.group(1) + newVersion)
    }
  }
}

def loadPlugins(): Seq[Plugin] = {
  val plugins = for {
    dir <- os.list(root).filter(d => os.isDir(d / "pkl") && d.last.startsWith("deder-"))
    schema <- os.list(dir / "pkl").filter(_.last.endsWith("Plugin.pkl"))
  } yield PluginVersion.findAllMatchIn(os.read(schema)).toList match {
    case List(m) => Plugin(dir.last, schema, m.group(2))
    case found   => fail(s"expected one plugin version in ${schema.relativeTo(root)}, found ${found.size}")
  }
  if plugins.isEmpty then fail("no plugins found (expected deder-*/pkl/*Plugin.pkl)")
  plugins
}

/** An evaluated deder.pkl: the config of its modules by id, and everything else, by property. */
case class BuildConfig(modules: Map[String, Json], shared: Map[String, Json])

object BuildConfig {

  /** The build config of every ref.
    *
    * Only deder.pkl is taken from the ref, the rest of the tree is HEAD's. So a newer Deder, whose config schema has
    * new fields, does not make every module look changed.
    */
  def load(refs: Seq[String]): Map[String, BuildConfig] = {
    val tree = os.temp.dir()
    try {
      val archive = tree / "head.tar"
      git("archive", "-o", archive.toString, "HEAD")
      os.proc("tar", "-xf", archive).call(cwd = tree)
      refs.map { ref =>
        os.write.over(tree / "deder.pkl", git("show", s"$ref:deder.pkl"))
        ref -> parse(eval(tree, ref))
      }.toMap
    } finally os.remove.all(tree)
  }

  private def eval(tree: os.Path, ref: String): String = {
    val result =
      try os.proc("pkl", "eval", "-f", "json", "deder.pkl").call(cwd = tree, check = false, stderr = os.Pipe)
      catch {
        case _: java.io.IOException =>
          fail("the pkl CLI is needed to compare deder.pkl: https://pkl-lang.org/main/current/pkl-cli/")
      }
    if result.exitCode != 0 then
      fail(s"cannot evaluate deder.pkl of $ref, set the plugins' versions by hand:\n${result.err.text()}")
    result.out.text()
  }

  private def parse(json: String): BuildConfig = {
    val properties = json.parseJson[Map[String, Json]]
    val modules = properties.get("modules").collect { case Json.Arr(values) => values }.getOrElse(Vector.empty)
    val modulesById = modules.collect { case m @ Json.Obj(fields) =>
      fields.get("id").collect { case Json.Str(id) => id -> m }
    }.flatten
    BuildConfig(modulesById.toMap, properties - "modules")
  }
}

/** Why each changed plugin needs a release, by plugin id. Each is compared with its own last release. */
def changeReasons(plugins: Seq[Plugin]): Map[String, String] = {
  val tags = git("tag").linesIterator.toSet
  plugins.filterNot(p => tags(p.lastTag)).foreach { p =>
    fail(s"${p.id} was last released as ${p.version}, but there is no tag ${p.lastTag} (try git fetch --tags)")
  }
  val lastTags = plugins.map(_.lastTag).distinct.sorted
  val configs = BuildConfig.load(lastTags :+ "HEAD")
  val head = configs("HEAD")

  lastTags.foreach { tag =>
    val shared = head.shared.keys.toSeq.sorted.filter(k => !configs(tag).shared.get(k).contains(head.shared(k)))
    if shared.nonEmpty then warnShared(s"deder.pkl's ${shared.mkString(", ")} changed since $tag")
    if git("diff", "--name-only", tag, "HEAD", "--", "PluginPklProject.pkl").nonEmpty then
      warnShared(s"PluginPklProject.pkl changed since $tag")
  }

  plugins.flatMap { p =>
    val configChanged = configs(p.lastTag).modules.get(p.id) != head.modules.get(p.id)
    val changed = Option.when(p.filesChanged)("files") ++ Option.when(configChanged)("build config")
    Option.when(changed.nonEmpty)(p.id -> s"${changed.mkString(" and ")} changed since ${p.version}")
  }.toMap
}

def checkVersion(version: String): Unit =
  if !version.matches(Version) || version.endsWith("-SNAPSHOT") then
    fail(s"not a release version: $version (expected e.g. 0.11.0)")

object Release {

  def main(args: Array[String]): Unit = ParserForMethods(this).runOrExit(args.toSeq)

  @main(doc = "Set the version of the plugins that changed since their last release")
  def prepare(
      @arg(positional = true, doc = "The version to release, e.g. 0.11.0")
      version: String,
      @arg(doc = "All plugins, also unchanged and snapshot-only ones")
      all: Flag,
      @arg(doc = "Also this plugin, e.g. deder-avro. Can be repeated")
      include: Seq[String],
      @arg(doc = "Not this plugin, even if it changed. Can be repeated")
      exclude: Seq[String],
      @arg(doc = "Only print what would be released")
      dryRun: Flag
  ): Unit = {
    import math.Ordering.Implicits.{infixOrderingOps, seqOrdering}

    checkVersion(version)
    if git("tag").linesIterator.contains(s"v$version") then fail(s"v$version is already released")
    if git("status", "--porcelain", "--untracked-files=no").nonEmpty then
      fail("there are uncommitted changes, commit them first")

    val plugins = loadPlugins()
    val unknown = (include ++ exclude).distinct.diff(plugins.map(_.id))
    if unknown.nonEmpty then fail(s"unknown plugins: ${unknown.mkString(", ")}")
    val both = include.distinct.intersect(exclude)
    if both.nonEmpty then fail(s"both included and excluded: ${both.mkString(", ")}")

    def numbers(v: String): Seq[Int] = v.takeWhile(_ != '-').split('.').toSeq.map(_.toInt)
    val newest = plugins.maxBy(p => numbers(p.version))
    if numbers(version) < numbers(newest.version) then fail(s"$version is older than ${newest.id} ${newest.version}")

    val (ready, others) = plugins.partition(_.version == version)
    ready.foreach(p => println(s"  ${p.id}: already set to $version"))

    val released = others.filterNot(_.snapshotOnly)
    val reasons = if all.value || released.isEmpty then Map.empty else changeReasons(released)
    val candidates = others.flatMap { p =>
      val reason =
        if all.value then Some("--all") else if include.contains(p.id) then Some("--include") else reasons.get(p.id)
      reason.map(p -> _)
    }
    val (excluded, selected) = candidates.partition((p, _) => exclude.contains(p.id))
    excluded.foreach((p, reason) => println(s"  ${p.id}: excluded ($reason)"))
    selected.foreach { (p, reason) =>
      println(s"  ${p.id}: ${p.version} -> $version ($reason)")
      if !dryRun.value then p.setVersion(version)
    }

    val count = ready.size + selected.size
    if count == 0 then println("No plugin changed, nothing to release.")
    else if dryRun.value then println(s"$count of ${plugins.size} plugins would be released.")
    else println(s"$count of ${plugins.size} plugins to release. Review the diff, commit it, and tag v$version.")
  }

  @main(doc = "Print the plugins that a release publishes")
  def list(
      @arg(positional = true, doc = "The released version, e.g. 0.11.0")
      version: String,
      @arg(doc = "Also the plugins without a release yet")
      withSnapshotOnly: Flag
  ): Unit = {
    checkVersion(version)
    val plugins = loadPlugins()
    val selected = plugins.filter(_.version == version)
    if selected.isEmpty then
      fail(s"no plugin has the version $version: run scripts/release.scala prepare $version before tagging")
    // Snapshot-only plugins have no JAR to release, but their Pkl packages are published with every release
    val snapshotOnly = if withSnapshotOnly.value then plugins.filter(_.snapshotOnly) else Seq.empty
    (selected ++ snapshotOnly).foreach(p => println(p.id))
  }
}
