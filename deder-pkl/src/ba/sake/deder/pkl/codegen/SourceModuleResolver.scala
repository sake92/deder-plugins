package ba.sake.deder.pkl.codegen

import java.nio.file.FileSystems
import scala.util.Try
import ba.sake.tupson.{JsonRW, parseJson}

/** Expands the `sourceModules` glob patterns, relative to a module root. */
object SourceModuleResolver {

  private val globChars = Set('*', '?', '[', '{')

  /** The `.pkl` files matched by `patterns`, sorted and without duplicates. */
  def resolve(moduleRoot: os.Path, patterns: Seq[String]): Seq[os.Path] =
    patterns.flatMap(pattern => resolvePattern(moduleRoot, pattern)).distinct.sorted

  /** The files to watch: the matched modules, every `.pkl` file next to them, the local files they import (also
    * indirectly), and the files of their Pkl project.
    */
  def watchedFiles(moduleRoot: os.Path, patterns: Seq[String]): Seq[os.Path] = {
    val modules = resolve(moduleRoot, patterns)
    val siblings = modules
      .map(_ / os.up)
      .distinct
      .flatMap(dir => os.list(dir).filter(p => os.isFile(p) && p.ext == "pkl"))
    val local = (modules ++ siblings).distinct
    (withImports(local) ++ modules.flatMap(projectFiles)).distinct.sorted
  }

  /** `files` and the local files they import, amend, extend or read, directly or not. */
  private def withImports(files: Seq[os.Path]): Seq[os.Path] = {
    val seen = collection.mutable.LinkedHashSet.empty[os.Path]
    val todo = collection.mutable.Queue.from(files)
    while todo.nonEmpty do {
      val file = todo.dequeue()
      if seen.add(file) && file.ext == "pkl" then todo.enqueueAll(references(file).filterNot(seen))
    }
    seen.toSeq
  }

  /** Local files a Pkl file refers to. Remote ones (`https:`, `package:`) and dependencies of the Pkl project
    * (`@name/...`, see [[projectFiles]]) are skipped.
    */
  private def references(file: os.Path): Seq[os.Path] = {
    val dir = file / os.up
    PklReferences.parse(os.read(file)).flatMap { case PklReference(uri, isGlob) =>
      if uri.startsWith("file:") then
        Try(os.Path(java.nio.file.Path.of(java.net.URI.create(uri)))).toOption.filter(os.isFile)
      else if uri.startsWith("@") || uri.matches("[A-Za-z][A-Za-z0-9+.-]+:.*") then Seq.empty
      else if isGlob then resolveGlob(dir, uri)
      else if uri.startsWith(".../") then
        // the nearest file of that name in the directories above
        parents(dir).drop(1).flatMap(d => Try(d / os.RelPath(uri.stripPrefix(".../"))).toOption).find(os.isFile)
      else Try(os.Path(uri, dir)).toOption.filter(os.isFile)
    }
  }

  /** `dir` and the directories above it, nearest first. */
  private def parents(dir: os.Path): Iterator[os.Path] =
    Iterator.iterate(dir)(_ / os.up).takeWhile(_.segmentCount > 0)

  private def resolveGlob(dir: os.Path, uri: String): Seq[os.Path] = {
    val (fixed, globbed) = uri.split('/').toSeq.filter(_.nonEmpty).span(s => !s.exists(globChars.contains))
    val start = if uri.startsWith("/") then os.root else dir
    Try(start / os.RelPath(fixed.mkString("/"))).toOption.toSeq.filter(os.isDir).flatMap { base =>
      resolvePattern(base, globbed.mkString("/"))
    }
  }

  /** `PklProject` and its resolved dependencies, from the nearest directory that has one, and the Pkl files of local
    * dependencies: other Pkl projects on this machine. Published packages never change.
    */
  private def projectFiles(module: os.Path): Seq[os.Path] =
    parents(module / os.up).find(dir => os.isFile(dir / "PklProject")).toSeq.flatMap { dir =>
      val resolved = dir / "PklProject.deps.json"
      val localFiles = localDependencies(resolved).filter(os.isDir).flatMap { project =>
        os.walk(project, skip = _.last.startsWith("."))
          .filter(p => os.isFile(p) && (p.ext == "pkl" || p.last == "PklProject"))
      }
      Seq(dir / "PklProject", resolved).filter(os.isFile) ++ localFiles
    }

  // The parts of PklProject.deps.json used here. Only local dependencies have a path.
  private case class ResolvedDependencies(resolvedDependencies: Map[String, ResolvedDependency]) derives JsonRW
  private case class ResolvedDependency(path: Option[String]) derives JsonRW

  /** Directories of the local dependencies. None for a broken file: the code generator reports that. */
  private def localDependencies(depsJson: os.Path): Seq[os.Path] =
    if !os.isFile(depsJson) then Seq.empty
    else
      Try(os.read(depsJson).parseJson[ResolvedDependencies]).toOption.toSeq
        .flatMap(_.resolvedDependencies.values.flatMap(_.path))
        .flatMap(path => Try(os.Path(path, depsJson / os.up)).toOption)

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
