package ba.sake.deder.avro

import java.util.Properties

/** One run of avrohugger: a module's Avro files, where the code goes, and the settings. */
private[avro] case class CodegenJob(files: Seq[os.Path], out: os.Path, scalaVersion: String, settings: AvroSettings) {

  /** The job file [[AvroWorker]] reads. */
  def toProperties: Properties = {
    val props = Properties()
    def set(key: String, value: Any): Unit = props.setProperty(key, value.toString)
    set("out", out)
    set("format", settings.format)
    set("scalaVersion", CodegenJob.partialVersion(scalaVersion))
    settings.types.foreach(set(_, _))
    settings.namespaceMapping.foreach((namespace, pkg) => set(s"namespace.$namespace", pkg))
    // Numbered with padding, so the worker keeps their order when it sorts the keys
    files.zipWithIndex.foreach((file, i) => set(f"file.$i%06d", file))
    props
  }
}

private[avro] object CodegenJob {

  private val extensions = Set("avsc", "avdl", "avpr", "avro")

  /** The Avro files in `inputDirs`. Hidden files are skipped. */
  def collectFiles(inputDirs: Seq[os.Path]): Seq[os.Path] =
    inputDirs
      .filter(os.isDir)
      .flatMap(dir =>
        os.walk(dir, skip = _.last.startsWith(".")).filter(p => os.isFile(p) && extensions.contains(p.ext)).sorted
      )
      .distinct

  /** `3.9` for `3.9.0`: what avrohugger takes as the Scala version of the generated code. */
  def partialVersion(scalaVersion: String): String = scalaVersion.split('.').take(2).mkString(".")
}
