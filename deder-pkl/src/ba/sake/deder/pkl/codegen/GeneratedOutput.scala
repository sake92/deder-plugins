package ba.sake.deder.pkl.codegen

/** Makes generated output deterministic, and updates output directories without touching unchanged files, so file
  * watchers and incremental compilation do not see spurious changes.
  */
object GeneratedOutput {

  /** Drops the comment lines of the generated `.properties` files under `dir`: one of them is a timestamp. */
  def normalizeProperties(dir: os.Path): Unit =
    if os.isDir(dir) then
      os.walk(dir).filter(p => os.isFile(p) && p.ext == "properties").foreach { file =>
        val lines = os.read.lines(file).filterNot(_.startsWith("#"))
        os.write.over(file, lines.map(_ + "\n").mkString)
      }

  /** Makes `to` hold exactly the files of `from` (which may be missing, meaning empty). Writes only files whose bytes
    * differ and deletes the rest. Returns the number of files written or deleted.
    */
  def syncDir(from: os.Path, to: os.Path): Int = {
    os.makeDir.all(to)
    val sourceFiles =
      if os.isDir(from) then os.walk(from).filter(os.isFile).map(_.relativeTo(from)).toSet
      else Set.empty[os.RelPath]
    var changes = 0
    sourceFiles.foreach { rel =>
      val bytes = os.read.bytes(from / rel)
      val target = to / rel
      if !os.isFile(target) || !java.util.Arrays.equals(os.read.bytes(target), bytes) then {
        if os.exists(target) then os.remove.all(target)
        os.write(target, bytes, createFolders = true)
        changes += 1
      }
    }
    // deepest first, so that emptied directories can be removed after their files
    os.walk(to).sortBy(-_.segmentCount).foreach { path =>
      val rel = path.relativeTo(to)
      if os.isFile(path) && !sourceFiles.contains(rel) then {
        os.remove(path)
        changes += 1
      } else if os.isDir(path) && os.list(path).isEmpty then os.remove(path)
    }
    changes
  }
}
