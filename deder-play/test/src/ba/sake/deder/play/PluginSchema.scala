package ba.sake.deder.play

/** The plugin's Pkl schema in this repository, for `PluginConfigEvaluator`: tests run in the project or the module root. */
object PluginSchema {
  val file: os.Path =
    Iterator
      .iterate(os.pwd)(_ / os.up)
      .takeWhile(_.segmentCount > 0)
      .flatMap(dir => Seq(dir / "pkl" / "PlayPlugin.pkl", dir / "deder-play" / "pkl" / "PlayPlugin.pkl"))
      .find(os.isFile)
      .getOrElse(throw new IllegalStateException("deder-play/pkl/PlayPlugin.pkl not found from " + os.pwd))
}
