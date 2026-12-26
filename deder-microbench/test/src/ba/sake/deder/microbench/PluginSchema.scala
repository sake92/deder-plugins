package ba.sake.deder.microbench

/** The plugin's Pkl schema in this repository, for `PluginConfigEvaluator`: tests run in the project or the module root. */
object PluginSchema {
  val file: os.Path =
    Iterator
      .iterate(os.pwd)(_ / os.up)
      .takeWhile(_.segmentCount > 0)
      .flatMap(dir => Seq(dir / "pkl" / "MicrobenchPlugin.pkl", dir / "deder-microbench" / "pkl" / "MicrobenchPlugin.pkl"))
      .find(os.isFile)
      .getOrElse(throw new IllegalStateException("deder-microbench/pkl/MicrobenchPlugin.pkl not found from " + os.pwd))
}
