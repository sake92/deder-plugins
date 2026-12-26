package ba.sake.deder.owasp

/** The plugin's Pkl schema in this repository, for `PluginConfigEvaluator`: tests run in the project or the module root. */
object PluginSchema {
  val file: os.Path =
    Iterator
      .iterate(os.pwd)(_ / os.up)
      .takeWhile(_.segmentCount > 0)
      .flatMap(dir => Seq(dir / "pkl" / "OwaspPlugin.pkl", dir / "deder-owasp-dependency-check" / "pkl" / "OwaspPlugin.pkl"))
      .find(os.isFile)
      .getOrElse(throw new IllegalStateException("deder-owasp-dependency-check/pkl/OwaspPlugin.pkl not found from " + os.pwd))
}
