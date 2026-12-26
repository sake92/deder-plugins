package ba.sake.deder.flyway

/** The plugin's Pkl schema in this repository, for `PluginConfigEvaluator`: tests run in the project or the module root. */
object PluginSchema {
  val file: os.Path =
    Iterator
      .iterate(os.pwd)(_ / os.up)
      .takeWhile(_.segmentCount > 0)
      .flatMap(dir => Seq(dir / "pkl" / "FlywayPlugin.pkl", dir / "deder-flyway" / "pkl" / "FlywayPlugin.pkl"))
      .find(os.isFile)
      .getOrElse(throw new IllegalStateException("deder-flyway/pkl/FlywayPlugin.pkl not found from " + os.pwd))
}
