package ba.sake.deder.jacoco

import org.jacoco.agent.AgentJar

/** The JaCoCo agent, bundled with the plugin, so it always matches the JaCoCo version that reads its data. */
object JacocoAgent {

  /** Extracts the agent JAR into `dir`. */
  def extract(dir: os.Path): os.Path = {
    val jar = dir / "jacocoagent.jar"
    os.makeDir.all(dir)
    AgentJar.extractTo(jar.toIO)
    jar
  }

  /** Attaches the agent to a test JVM. Forked test JVMs append to the same file; the agent locks it while writing. */
  def jvmOption(agent: os.Path, execFile: os.Path): String =
    s"-javaagent:$agent=destfile=$execFile,append=true"
}
