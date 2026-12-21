package ba.sake.deder.pkl.codegen

import ba.sake.deder.pkl.config.ResolvedJavaCodegen

/** Runs `pkl-codegen-java` in its own JVM. It needs a `pkl-core` of its own version, which may differ from the one
  * the Deder server shares with plugins, so it cannot run in the plugin's classloader.
  */
object CodegenRunner {

  final case class Output(javaDir: os.Path, resourcesDir: os.Path)

  /** Generates into `workDir`, which is emptied first, and normalizes the result. */
  def run(
      javaExecutable: os.Path,
      classpath: Seq[os.Path],
      config: ResolvedJavaCodegen,
      sourceModules: Seq[os.Path],
      workDir: os.Path,
      cwd: os.Path
  ): Output = {
    if os.exists(workDir) then os.remove.all(workDir)
    os.makeDir.all(workDir)
    val command = CodegenCommandBuilder.command(javaExecutable, classpath, config, sourceModules, workDir)
    val result = os.proc(command).call(cwd = cwd, check = false, mergeErrIntoOut = true)
    if result.exitCode != 0 then
      throw RuntimeException(
        s"pkl-codegen-java failed with exit code ${result.exitCode}:\n${result.out.text().trim}"
      )
    val output = Output(workDir / "java", workDir / "resources")
    GeneratedOutput.normalizeProperties(output.resourcesDir)
    output
  }

  /** `javaHome/bin/java`, or the server's own JVM, which is new enough for Pkl (17+). */
  def javaExecutable(javaHome: Option[os.Path]): os.Path = {
    val home = javaHome.getOrElse(os.Path(System.getProperty("java.home")))
    val exe = if scala.util.Properties.isWin then "java.exe" else "java"
    home / "bin" / exe
  }
}
