package ba.sake.deder.stryker

/** The plugin's Pkl schema in this repository, for `PluginConfigEvaluator`: tests run in the project or the module root. */
object PluginSchema {
  val file: os.Path =
    Iterator
      .iterate(os.pwd)(_ / os.up)
      .takeWhile(_.segmentCount > 0)
      .flatMap(dir => Seq(dir / "pkl" / "Stryker4sPlugin.pkl", dir / "deder-stryker4s" / "pkl" / "Stryker4sPlugin.pkl"))
      .find(os.isFile)
      .getOrElse(throw new IllegalStateException("deder-stryker4s/pkl/Stryker4sPlugin.pkl not found from " + os.pwd))
}
