package ba.sake.deder.caliban

import java.util.Properties

/** One run of Caliban codegen: a schema (a file path or a URL), where the code goes, and the settings. */
private[caliban] case class CodegenJob(
    schemaPath: String,
    toPath: os.Path,
    codegen: CodegenSettings,
    headers: Seq[(String, String)] = Seq.empty,
    supportIsRepeatable: Option[Boolean] = None,
    supportDeprecatedArgs: Option[Boolean] = None
) {

  /** The job file [[CalibanWorker]] reads. `scalafmtRoot` resolves a relative `scalafmtPath`. */
  def toProperties(scalafmtRoot: os.Path): Properties = {
    val props = Properties()
    def set(key: String, value: Any): Unit = props.setProperty(key, value.toString)
    set("schemaPath", schemaPath)
    set("toPath", toPath)
    set("genType", codegen.genType)
    set("packageName", codegen.packageName)
    codegen.clientName.foreach(set("clientName", _))
    set("genView", codegen.genView)
    set("splitFiles", codegen.splitFiles)
    set("extensibleEnums", codegen.extensibleEnums)
    set("excludeDeprecated", codegen.excludeDeprecated)
    codegen.effect.foreach(set("effect", _))
    set("abstractEffectType", codegen.abstractEffectType)
    set("preserveInputNames", codegen.preserveInputNames)
    set("addDerives", codegen.addDerives)
    codegen.envForDerives.foreach(set("envForDerives", _))
    set("enableFmt", codegen.enableFmt)
    codegen.scalafmtPath.foreach(path => set("fmtPath", os.Path(path, scalafmtRoot)))
    codegen.scalarMappings.foreach((graphql, scala) => set(s"scalar.$graphql", scala))
    // Numbered with padding, so the worker keeps their order when it sorts the keys
    codegen.imports.zipWithIndex.foreach((imp, i) => set(f"import.$i%05d", imp))
    headers.foreach((name, value) => set(s"header.$name", value))
    supportIsRepeatable.foreach(set("supportIsRepeatable", _))
    supportDeprecatedArgs.foreach(set("supportDeprecatedArgs", _))
    props
  }
}

private[caliban] object CodegenJob {

  /** Jobs for the schema files and the URLs of a module, like the sbt plugin: a file with entries in `schemas` gets one
    * job per entry, other files one job with the module's `codegen`.
    */
  def plan(
      settings: CalibanSettings,
      moduleRoot: os.Path,
      files: Seq[(os.Path, os.Path)],
      out: os.Path
  ): Seq[CodegenJob] = {
    val fileJobs = files.flatMap { (file, inputDir) =>
      val entries = settings.schemas.filter(_.file.exists(f => os.Path(f, moduleRoot) == file))
      val schemaName = file.last.stripSuffix(".graphql")
      if entries.isEmpty then {
        val codegen = named(settings.codegen, schemaName)
        Seq(CodegenJob(file.toString, outputPath(out, codegen), codegen))
      } else
        entries.map(e =>
          val codegen = named(e.codegen, schemaName)
          CodegenJob(
            file.toString,
            outputPath(out, codegen),
            codegen,
            e.headers,
            e.supportIsRepeatable,
            e.supportDeprecatedArgs
          )
        )
    }
    val urlJobs = settings.schemas.flatMap { e =>
      e.url.map { url =>
        val schemaName = url.takeWhile(_ != '?').split('/').filter(_.nonEmpty).lastOption.getOrElse("Client")
        val codegen = named(e.codegen, schemaName)
        CodegenJob(
          url,
          outputPath(out, codegen),
          codegen,
          e.headers,
          e.supportIsRepeatable,
          e.supportDeprecatedArgs
        )
      }
    }
    fileJobs ++ urlJobs
  }

  /** The settings with a client name: Caliban would otherwise take it from the output path, which works only in sbt's
    * directory layout.
    */
  def named(codegen: CodegenSettings, schemaName: String): CodegenSettings =
    codegen.copy(clientName = codegen.clientName.orElse(Some(objectName(schemaName))))

  /** `<out>/<package dirs>/<clientName>.scala`, or the package directory with `splitFiles`. */
  def outputPath(out: os.Path, codegen: CodegenSettings): os.Path = {
    val dir = codegen.packageName.split('.').foldLeft(out)(_ / _)
    if codegen.splitFiles then dir else dir / s"${codegen.clientName.getOrElse("Client")}.scala"
  }

  /** The schema name if it is a valid Scala name, like in the sbt plugin, else one made from it: `MyApi` for `my-api`.
    */
  def objectName(schemaName: String): String =
    if schemaName.matches("[A-Za-z_][A-Za-z0-9_]*") then schemaName
    else {
      val parts = schemaName.split("[^A-Za-z0-9_]+").filter(_.nonEmpty)
      val name = parts.map(_.capitalize).mkString
      if name.isEmpty then "Client" else if name.head.isDigit then s"Client$name" else name
    }
}
