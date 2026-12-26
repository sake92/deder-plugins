package ba.sake.deder.springboot

/** The plugin's Pkl schema in this repository, for `PluginConfigEvaluator`: tests run in the project or the module root. */
object PluginSchema {
  val file: os.Path =
    Iterator
      .iterate(os.pwd)(_ / os.up)
      .takeWhile(_.segmentCount > 0)
      .flatMap(dir => Seq(dir / "pkl" / "SpringBootPlugin.pkl", dir / "deder-spring-boot" / "pkl" / "SpringBootPlugin.pkl"))
      .find(os.isFile)
      .getOrElse(throw new IllegalStateException("deder-spring-boot/pkl/SpringBootPlugin.pkl not found from " + os.pwd))
}
