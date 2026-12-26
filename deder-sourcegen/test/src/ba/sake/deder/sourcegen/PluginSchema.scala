package ba.sake.deder.sourcegen

/** The plugin's Pkl schema in this repository, for `PluginConfigEvaluator`: tests run in the project or the module root. */
object PluginSchema {
  val file: os.Path =
    Iterator
      .iterate(os.pwd)(_ / os.up)
      .takeWhile(_.segmentCount > 0)
      .flatMap(dir => Seq(dir / "pkl" / "SourcegenPlugin.pkl", dir / "deder-sourcegen" / "pkl" / "SourcegenPlugin.pkl"))
      .find(os.isFile)
      .getOrElse(throw new IllegalStateException("deder-sourcegen/pkl/SourcegenPlugin.pkl not found from " + os.pwd))
}
