package ba.sake.deder.smithy4s

/** The plugin's Pkl schema in this repository, for `PluginConfigEvaluator`: tests run in the project or the module root. */
object PluginSchema {
  val file: os.Path =
    Iterator
      .iterate(os.pwd)(_ / os.up)
      .takeWhile(_.segmentCount > 0)
      .flatMap(dir => Seq(dir / "pkl" / "Smithy4sPlugin.pkl", dir / "deder-smithy4s" / "pkl" / "Smithy4sPlugin.pkl"))
      .find(os.isFile)
      .getOrElse(throw new IllegalStateException("deder-smithy4s/pkl/Smithy4sPlugin.pkl not found from " + os.pwd))
}
