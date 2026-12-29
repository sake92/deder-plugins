package ba.sake.deder.japicmp

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.config.DederProject.{DederModule, JavaModule, ModuleType}
import ba.sake.deder.plugins.Japicmp

private[japicmp] object JapicmpTasks {

  private val category = "japicmp"
  private val moduleTypes: Set[ModuleType] = Set(ModuleType.JAVA, ModuleType.SCALA)

  def all(config: Japicmp.JapicmpPluginConfig, core: CoreTasks): Seq[PluginTask[?]] = {
    val pluginConfig = configTask(config)
    val compare = compareTask(config, pluginConfig, core)
    Seq(pluginConfig, compare, checkTask(compare), reportTask(compare))
  }

  /** The other tasks depend on this task, so they run again in watch mode when the config changes. A hash, because the
    * config can hold secrets and task results are printed and stored on disk.
    */
  private def configTask(config: Japicmp.JapicmpPluginConfig): PluginTask[String] =
    TaskBuilder
      .configValue[String]("japicmpConfig")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Hash of the japicmp plugin config of the module")
      .withCategory(category)
      .build { ctx =>
        // the comparison also reads `publish` of the module
        val settings = JapicmpSettings.resolve(ctx.module.id, config)
        summon[Hashable[String]].hash(s"$settings publish=${isPublished(ctx.module)}")
      }

  /** Writes the module's reports. The result is None when there is nothing to compare. */
  private def compareTask(
      config: Japicmp.JapicmpPluginConfig,
      configTask: TaskRef[String],
      core: CoreTasks
  ): PluginTask[Option[ModuleReport]] =
    TaskBuilder[Option[ModuleReport]]("japicmpCompare")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Compare the module's API with an old version and write reports. Never fails because of changes")
      .withCategory(category)
      .dependsOn(core.jar)
      .dependsOn(core.compileClasspath)
      .dependsOn(core.publishCoordinates)
      .dependsOn(core.scalaVersion)
      .dependsOn(configTask)
      .build { ctx =>
        val (jar, compileClasspath, coordinates, scalaVersion, _) = ctx.depResults
        val settings = JapicmpSettings.resolve(ctx.module.id, config).withArgs(JapicmpArgs.parse(ctx.args))
        val published = coordinates.filter(_ => isPublished(ctx.module))

        def fetch(declarations: Seq[String]): Seq[os.Path] =
          try ctx.fetchDependencies(FetchRequest(declarations.map(Dependency(_, scalaVersion))))
          catch {
            case e: Exception =>
              throw RuntimeException(s"Could not resolve ${declarations.mkString(", ")}: ${e.getMessage}", e)
          }
        def fetchSide(declarations: Seq[String]): ApiSide =
          ApiSide(
            jars = declarations.flatMap(d => fetch(Seq(intransitive(d)))).filter(_.ext == "jar").distinct,
            classpath = fetch(declarations)
          )

        settings.comparison(published) match {
          case Left(reason) =>
            ctx.log.info(s"Nothing to compare: $reason")
            None
          case Right(comparison) =>
            val out = ctx.out / "reports"
            os.remove.all(out)
            os.remove.all(ctx.out / "current")
            os.makeDir.all(out)
            val newSide = comparison.newArtifact match {
              case Some(artifact) => fetchSide(Seq(artifact))
              case None           =>
                // japicmp reads the version from the file name
                val name = coordinates.fold(ctx.module.id)(c => s"${c.artifactId}-${c.version}")
                val named = ctx.out / "current" / s"$name.jar"
                os.copy(jar, named, createFolders = true)
                ApiSide(Seq(named), compileClasspath)
            }
            val result = JapicmpRun.run(
              toolClasspath = fetch(Seq(JapicmpRun.dependency(settings.japicmpVersion))),
              oldSide = fetchSide(comparison.old),
              newSide = newSide,
              settings = settings,
              out = out,
              debug = ctx.log.debug
            )
            Some(
              ModuleReport(
                moduleId = ctx.module.id,
                oldLabel = comparison.old.mkString(", "),
                newLabel = comparison.newArtifact.getOrElse(coordinates.fold("current code")(_.toString)),
                semver = result.semver,
                incompatibility = result.incompatibility,
                dir = out
              )
            )
        }
      }

  private def checkTask(compare: TaskRef[Option[ModuleReport]]): PluginTask[String] =
    TaskBuilder[String]("japicmp")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Compare the module's API with an old version. Fails for the changes the config forbids")
      .withCategory(category)
      .dependsOn(compare)
      .build { ctx =>
        val Tuple1(result) = ctx.depResults
        result.fold("Nothing to compare") { report =>
          val message = s"${report.summary}\nReports: ${report.dir.relativeTo(ctx.projectRoot)}"
          ctx.log.info(message)
          report.incompatibility.foreach(problem => throw RuntimeException(s"Forbidden API changes: $problem"))
          message
        }
      }

  /** Transitive, so a module that depends on all the published ones gets a report of the whole project. */
  private def reportTask(compare: TaskRef[Option[ModuleReport]]): PluginTask[Seq[ModuleReport]] =
    TaskBuilder[Seq[ModuleReport]]("japicmpReport")
      .withSupportedModuleTypes(moduleTypes)
      .withDescription("Write one API report for the module and the modules it depends on")
      .withCategory(category)
      .withTransitive(true)
      .dependsOn(compare)
      .build { ctx =>
        val Tuple1(own) = ctx.depResults
        val reports = (own.toSeq ++ ctx.transitiveResults.flatten.flatten).distinctBy(_.moduleId)
        if reports.isEmpty then ctx.log.info("No API reports: nothing to compare")
        else {
          os.makeDir.all(ctx.out)
          CombinedReport.write(reports, ctx.out)
          val file = (ctx.out / CombinedReport.HtmlFile).relativeTo(ctx.projectRoot)
          ctx.log.info(s"API report of ${reports.map(_.moduleId).mkString(", ")}: $file")
        }
        reports
      }

  private def isPublished(module: DederModule): Boolean = module match {
    case m: JavaModule => m.publish
    case _             => false
  }

  private def intransitive(declaration: String): String =
    if declaration.split(',').contains("intransitive") then declaration else s"$declaration,intransitive"
}
