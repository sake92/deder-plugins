package ba.sake.deder.mima

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.{DederModule, JavaModule, ModuleType}
import ba.sake.deder.plugins.Mima

object MimaTasks {

  private val supportedModuleTypes: Set[ModuleType] =
    Set(ModuleType.JAVA, ModuleType.SCALA, ModuleType.SCALA_JS, ModuleType.SCALA_NATIVE)

  /** Previous artifact declarations to fetch, paired with the version used for versioned filters. */
  def previousDeclarations(
      moduleId: String,
      config: ResolvedMimaConfig,
      pom: Option[ArtifactCoordinates]
  ): Seq[(declaration: String, version: String)] =
    if config.previousArtifacts.nonEmpty then config.previousArtifacts.map(d => (d, versionOf(d)))
    else if config.previousVersions.isEmpty then Seq.empty
    else {
      val p = pom.getOrElse(
        throw new IllegalArgumentException(
          s"Module $moduleId has no pomSettings, so previous artifacts cannot be derived from previousVersions. " +
            "Set pomSettings on the module or configure previousArtifacts in the mima plugin."
        )
      )
      // pomSettings.artifactId already carries the platform/Scala suffix, e.g. mylib_3
      config.previousVersions.map(v => (s"${p.groupId}:${p.artifactId}:$v", v))
    }

  /** Why the check does not run for a module, if it does not. Unpublished modules have nothing to compare against. */
  def skipReason(moduleId: String, config: ResolvedMimaConfig, published: Boolean): Option[String] =
    if !config.enabled then Some(s"MiMa is disabled for module $moduleId")
    else if !published then Some(s"MiMa skipped for module $moduleId: not published (publish = false)")
    else if config.previousVersions.isEmpty && config.previousArtifacts.isEmpty then
      Some(s"MiMa skipped for module $moduleId: no previousVersions or previousArtifacts configured")
    else None

  private def isPublished(module: DederModule): Boolean = module match {
    case m: JavaModule => m.publish
    case _             => false
  }

  private[mima] def versionOf(declaration: String): String =
    declaration.takeWhile(_ != ',').split(':').last

  private def intransitive(declaration: String): String =
    if declaration.contains(",") then declaration else s"$declaration,intransitive"

  /** `mimaReportBinaryIssues` depends on this task, so it runs again in watch mode when the config changes. A hash,
    * because the config can hold secrets and task results are printed and stored on disk.
    */
  def configTask(config: Mima.MimaPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("mimaConfig")
      .withSupportedModuleTypes(supportedModuleTypes)
      .withDescription("Hash of the mima plugin config of the module")
      .withCategory("MiMa")
      .build { ctx =>
        // the check also reads `publish` of the module
        val resolved = MimaConfigNormalizer.normalize(ctx.module.id, config)
        summon[Hashable[String]].hash(s"$resolved publish=${isPublished(ctx.module)}")
      }

  def reportBinaryIssuesTask(
      config: Mima.MimaPluginConfig,
      configTask: TaskRef[String],
      core: CoreTasks
  ): PluginTask[String] =
    TaskBuilder[String]("mimaReportBinaryIssues").withSupportedModuleTypes(supportedModuleTypes).withCategory("MiMa")
      .withDescription("Check binary compatibility against previously published versions with MiMa")
      .dependsOn(core.jar)
      .dependsOn(core.runClasspath)
      .dependsOn(core.publishCoordinates)
      .dependsOn(core.scalaVersion)
      .dependsOn(configTask)
      .build { ctx =>
        val (jar, classpath, pom, scalaVersion, _) = ctx.depResults
        val moduleId = ctx.module.id
        val resolved = MimaConfigNormalizer.normalize(moduleId, config)
        def info(msg: String): Unit = ctx.log.info(msg)

        skipReason(moduleId, resolved, isPublished(ctx.module)) match {
          case Some(reason) =>
            info(reason)
            reason
          case None =>
            val previous = previousDeclarations(moduleId, resolved, pom).map { (declaration, version) =>
              val dependency = Dependency(intransitive(declaration), scalaVersion)
              val files =
                try ctx.fetchDependencies(FetchRequest(Seq(dependency)))
                catch {
                  case e: Exception =>
                    throw new RuntimeException(s"Could not resolve previous artifact $declaration: ${e.getMessage}", e)
                }
              val file = files
                .find(_.last.endsWith(".jar"))
                .getOrElse(throw new RuntimeException(s"No jar found for previous artifact $declaration"))
              PreviousArtifact(declaration, version, file)
            }
  
            val reports = MimaChecker.check(
              classpath = classpath,
              current = jar,
              previous = previous,
              config = resolved,
              warn = msg => ctx.log.warn(msg)
            )
            reports.foreach { r =>
              val filtered = if r.filteredCount > 0 then s" (${r.filteredCount} filtered)" else ""
              val summary = s"MiMa: ${r.problems.size} problem(s) against ${r.previous.label}$filtered"
              if r.problems.isEmpty then info(summary)
              else ctx.log.error(formatProblems(summary, r.problems))
            }
  
            val total = reports.map(_.problems.size).sum
            if total > 0 then
              throw new RuntimeException(s"MiMa found $total binary compatibility problem(s), see the log above")
            val versions = previous.map(_.version).mkString(", ")
            s"Binary compatibility check passed for $moduleId against $versions"
        }
      }

  private[mima] def formatProblems(summary: String, problems: Seq[ReportedProblem]): String =
    (summary +: problems.map { p =>
      s"  * [${p.direction}] ${p.description}\n      filter with: ${p.filterSuggestion}"
    }).mkString("\n")
}
