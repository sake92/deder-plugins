package ba.sake.deder.jmh

/** The plugin's Pkl schema in this repository, for `PluginConfigEvaluator`: tests run in the project or the module root. */
object PluginSchema {
  val file: os.Path =
    Iterator
      .iterate(os.pwd)(_ / os.up)
      .takeWhile(_.segmentCount > 0)
      .flatMap(dir => Seq(dir / "pkl" / "JmhPlugin.pkl", dir / "deder-jmh" / "pkl" / "JmhPlugin.pkl"))
      .find(os.isFile)
      .getOrElse(throw new IllegalStateException("deder-jmh/pkl/JmhPlugin.pkl not found from " + os.pwd))
}
