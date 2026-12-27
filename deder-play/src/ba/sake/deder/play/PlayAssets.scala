package ba.sake.deder.play

private[play] object PlayAssets {

  /** Where Play's `Assets` controller looks for files on the classpath. */
  val prefix = "public"

  /** Files in `dirs`, without hidden ones like `.DS_Store`. */
  def collect(dirs: Seq[os.Path]): Seq[os.Path] =
    filesByDir(dirs).map(_._2)

  /** Copies the files in `dirs` to `public/` in `out`, with their paths relative to their directory. */
  def copy(dirs: Seq[os.Path], out: os.Path): Int = {
    val targets = filesByDir(dirs).map((dir, file) => file -> file.relativeTo(dir))
    targets.groupMap(_._2)(_._1).find(_._2.size > 1).foreach { (path, files) =>
      throw RuntimeException(s"More than one asset for $prefix/$path: ${files.mkString(", ")}")
    }
    targets.foreach((file, path) => os.copy(file, out / prefix / path, createFolders = true))
    targets.size
  }

  private def filesByDir(dirs: Seq[os.Path]): Seq[(os.Path, os.Path)] =
    dirs.distinct.filter(os.isDir).flatMap { dir =>
      os.walk(dir, skip = _.last.startsWith(".")).filter(os.isFile).sorted.map(dir -> _)
    }
}
