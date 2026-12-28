package ba.sake.deder.stryker

/** Which compiler and options the mutated sources of a module are compiled with. */
private[stryker] object ScalaCompilers {

  def isScala3(scalaVersion: String): Boolean = scalaVersion.startsWith("3.")

  /** `3`, `2.13` or `2.12`. */
  def binaryVersion(scalaVersion: String): String =
    if isScala3(scalaVersion) then "3" else scalaVersion.split('.').take(2).mkString(".")

  def dependency(scalaVersion: String): String =
    if isScala3(scalaVersion) then s"org.scala-lang:scala3-compiler_3:$scalaVersion"
    else s"org.scala-lang:scala-compiler:$scalaVersion"

  /** Stryker4s' name of the dialect to parse the sources with. */
  def dialect(scalaVersion: String, scalacOptions: Seq[String]): String =
    if isScala3(scalaVersion) then "scala3"
    else {
      val source3 = if scalacOptions.exists(_.startsWith("-Xsource:3")) then "source3" else ""
      s"scala${binaryVersion(scalaVersion).replace(".", "")}$source3"
    }

  /** Options set by the worker, or that write files. */
  private val droppedWithValue = Set("-d", "-classpath", "-cp", "-sourceroot", "-semanticdb-target", "-coverage-out")

  /** Mutated code causes warnings, so none are enabled: some would be errors. Stryker4s prints code with braces, which
    * the syntax options could refuse. `-rewrite` would change the original sources.
    */
  private val droppedPrefixes = Seq(
    "-W",
    "-Ywarn",
    "-Xlint",
    "-Xfatal-warnings",
    "-Ycheck-all-patmat",
    "-new-syntax",
    "-old-syntax",
    "-indent",
    "-no-indent",
    "-rewrite",
    "-coverage-",
    "-semanticdb",
    "-Xsemanticdb",
    "-Ysemanticdb",
    "-P:semanticdb"
  )

  /** The module's options without the ones that don't work for mutated code. */
  def optionsForMutatedCode(scalacOptions: Seq[String]): Seq[String] = {
    val result = Seq.newBuilder[String]
    var skipNext = false
    scalacOptions.foreach { option =>
      // both spellings, -rewrite and --rewrite
      val name = if option.startsWith("--") then option.drop(1) else option
      if skipNext then skipNext = false
      else if droppedWithValue(name) then skipNext = true
      else if !droppedPrefixes.exists(name.startsWith) then result += option
    }
    result.result()
  }
}
