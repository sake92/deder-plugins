package ba.sake.deder.sourcegen

import java.io.File

object ScriptRunner:

  /** Writes the JSON config file and returns its absolute path. */
  def writeConfig(
      outDir: os.Path,
      config: ResolvedModuleConfig,
      moduleId: String,
      moduleRoot: String,
      scalaVersion: String,
      moduleType: String
  ): os.Path =
    val configFile = outDir / os.up / "sourcegen-config.json"
    val json = buildConfigJson(outDir, config, moduleId, moduleRoot, scalaVersion, moduleType)
    os.write(configFile, json)
    configFile

  /** Runs each `@main` of the compiled scripts, one after another, each in its own JVM: a script can then exit or
    * change global state without affecting the Deder server. Its output is logged as it comes.
    */
  def runScripts(
      classesDir: os.Path,
      classpath: Seq[os.Path],
      configPath: os.Path,
      cwd: os.Path,
      log: String => Unit
  ): Unit =
    val mainClasses = discoverMainClasses(classesDir, classpath)
    if mainClasses.isEmpty then log("No @main entry points found in compiled scripts")
    else
      val java = os.Path(System.getProperty("java.home")) / "bin" / "java"
      val runClasspath = (classpath :+ classesDir).map(_.toString).mkString(File.pathSeparator)
      mainClasses.foreach { mainClass =>
        log(s"Running sourcegen script: $mainClass")
        val result = os
          .proc(java, "-cp", runClasspath, mainClass, configPath)
          .call(cwd = cwd, stdout = os.ProcessOutput.Readlines(log), mergeErrIntoOut = true, check = false)
        if result.exitCode != 0 then
          throw RuntimeException(s"Sourcegen script $mainClass failed with exit code ${result.exitCode}, see its output above")
      }

  /** Names of the classes in classesDir that have a public static main(String[]) method. */
  private def discoverMainClasses(classesDir: os.Path, classpath: Seq[os.Path]): Seq[String] =
    val urls = (classesDir +: classpath).distinct.map(_.toNIO.toUri.toURL)
    val classLoader = new java.net.URLClassLoader(urls.toArray, ClassLoader.getPlatformClassLoader)
    try
      os.walk(classesDir).filter(_.ext == "class").sorted.flatMap { classFile =>
        val className = classFile.relativeTo(classesDir).segments.mkString(".").stripSuffix(".class")
        try
          val mods = classLoader.loadClass(className).getMethod("main", classOf[Array[String]]).getModifiers
          Option.when(java.lang.reflect.Modifier.isStatic(mods) && java.lang.reflect.Modifier.isPublic(mods))(className)
        catch case _: ClassNotFoundException | _: NoSuchMethodException => None
      }
    finally classLoader.close()

  /** Builds the JSON config string manually (no external JSON lib needed). */
  private def buildConfigJson(
      outDir: os.Path,
      config: ResolvedModuleConfig,
      moduleId: String,
      moduleRoot: String,
      scalaVersion: String,
      moduleType: String
  ): String =
    val absoluteOutDir = outDir.toString
    val absoluteModuleRoot = os.Path(moduleRoot)

    val extraJson = config.extra.map { case (k, v) =>
      s"""    "${escapeJson(k)}": "${escapeJson(v)}""""
    }.mkString(",\n")

    s"""|{
        |  "outDir": "${escapeJson(absoluteOutDir)}",
        |  "module": {
        |    "id": "${escapeJson(moduleId)}",
        |    "root": "${escapeJson(absoluteModuleRoot.toString)}",
        |    "scalaVersion": "${escapeJson(scalaVersion)}",
        |    "moduleType": "${escapeJson(moduleType)}"
        |  },
        |  "config": {
        |$extraJson
        |  }
        |}""".stripMargin

  private def escapeJson(s: String): String =
    s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
