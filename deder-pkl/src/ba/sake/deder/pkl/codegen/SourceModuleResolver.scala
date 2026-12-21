package ba.sake.deder.pkl.codegen

import java.nio.file.FileSystems

/** Expands the `sourceModules` glob patterns, relative to a module root. */
object SourceModuleResolver {

  private val globChars = Set('*', '?', '[', '{')

  /** The `.pkl` files matched by `patterns`, sorted and without duplicates. */
  def resolve(moduleRoot: os.Path, patterns: Seq[String]): Seq[os.Path] =
    patterns.flatMap(pattern => resolvePattern(moduleRoot, pattern)).distinct.sorted

  /** The files to watch: the matched modules plus every `.pkl` file next to them, which covers local relative
    * imports like `import "Common.pkl"`.
    */
  def watchedFiles(moduleRoot: os.Path, patterns: Seq[String]): Seq[os.Path] = {
    val modules = resolve(moduleRoot, patterns)
    val siblings = modules
      .map(_ / os.up)
      .distinct
      .flatMap(dir => os.list(dir).filter(p => os.isFile(p) && p.ext == "pkl"))
    (modules ++ siblings).distinct.sorted
  }

  private def resolvePattern(moduleRoot: os.Path, pattern: String): Seq[os.Path] = {
    val segments = pattern.replace('\\', '/').split('/').toSeq.filter(s => s.nonEmpty && s != ".")
    val (fixed, globbed) = segments.span(segment => !segment.exists(globChars.contains))
    val base = moduleRoot / os.RelPath(fixed.mkString("/"))
    if globbed.isEmpty then Seq(base).filter(os.isFile)
    else if !os.isDir(base) then Seq.empty
    else {
      val matcher = FileSystems.getDefault.getPathMatcher("glob:" + globbed.mkString("/"))
      os.walk(base)
        .filter(os.isFile)
        .filter(file => matcher.matches(file.relativeTo(base).toNIO))
    }
  }
}
