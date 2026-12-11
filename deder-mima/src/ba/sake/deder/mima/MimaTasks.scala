package ba.sake.deder.mima

import ba.sake.deder.{*, given}
import ba.sake.deder.config.DederProject.{DederModule, JavaModule, ModuleType}
import ba.sake.deder.deps.Dependency
import ba.sake.deder.plugins.Mima
import ba.sake.deder.publish.PomSettings

object MimaTasks {

  private val supportedModuleTypes: Set[ModuleType] =
    Set(ModuleType.JAVA, ModuleType.SCALA, ModuleType.SCALA_JS, ModuleType.SCALA_NATIVE)

  /** Previous artifact declarations to fetch, paired with the version used for versioned filters. */
  def previousDeclarations(
      moduleId: String,
      config: ResolvedMimaConfig,
      pom: Option[PomSettings]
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

  def reportBinaryIssuesTask(
      config: Mima.MimaPluginConfig,
      core: CoreTasksApi
  ): AbstractTask[String] =
    TaskBuilder
      .make[String](
        name = "mimaReportBinaryIssues",
        supportedModuleTypes = supportedModuleTypes,
        category = "MiMa"
      )
      .withDescription("Check binary compatibility against previously published versions with MiMa")
      .dependsOn(core.jarTask)
      .dependsOn(core.runClasspathTask)
      .dependsOn(core.pomSettingsTask)
      .dependsOn(core.scalaVersionTask)
      .build { ctx =>
        val (jar, classpath, pom, scalaVersion) = ctx.depResults
        val moduleId = ctx.module.id
        val resolved = MimaConfigNormalizer.normalize(moduleId, config)
        def info(msg: String): Unit = ctx.notifications.add(ServerNotification.logInfo(msg, Some(moduleId)))

        skipReason(moduleId, resolved, isPublished(ctx.module)) match {
          case Some(reason) =>
            info(reason)
            reason
          case None =>
            val previous = previousDeclarations(moduleId, resolved, pom).map { (declaration, version) =>
              val dependency = Dependency.make(intransitive(declaration), scalaVersion)
              val files =
                try ctx.dependencyResolver.fetchFiles(Seq(dependency), Some(ctx.notifications))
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
              current = jar.absPath,
              previous = previous,
              config = resolved,
              warn = msg => ctx.notifications.add(ServerNotification.logWarning(msg, Some(moduleId)))
            )
            reports.foreach { r =>
              val filtered = if r.filteredCount > 0 then s" (${r.filteredCount} filtered)" else ""
              val summary = s"MiMa: ${r.problems.size} problem(s) against ${r.previous.label}$filtered"
              if r.problems.isEmpty then info(summary)
              else ctx.notifications.add(ServerNotification.logError(formatProblems(summary, r.problems), Some(moduleId)))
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
