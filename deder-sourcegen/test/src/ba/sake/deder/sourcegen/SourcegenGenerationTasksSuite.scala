package ba.sake.deder.sourcegen

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.plugins.Sourcegen
import ba.sake.tupson.JsonRW
import scala.jdk.CollectionConverters.*
import java.util.{Map as JMap, List as JList}

class SourcegenGenerationTasksSuite extends munit.FunSuite:

  def makeConfig(): Sourcegen.SourcegenPluginConfig =
    val defaults = Sourcegen.ModuleDefaults(
      true, JList.of(), "deder/sourcegen", null, "main", JMap.of()
    )
    new Sourcegen.SourcegenPluginConfig(defaults, JMap.of())

  private def constantTask[T: JsonRW: Hashable](name: String, value: T): PluginTask[T] =
    TaskBuilder[T](name).build(_ => value)

  test("scriptSourceFilesTask has correct name and settings") {
    val config = makeConfig()
    val task = SourcegenGenerationTasks.scriptSourceFilesTask(config)

    assertEquals(task.name, "sourcegenDiscoverScripts")
  }

  test("sourceGeneratorTask has correct name and kind") {
    val config = makeConfig()
    val discoverTask = SourcegenGenerationTasks.scriptSourceFilesTask(config)
    val allDepsTask = constantTask("allDependencies", Seq.empty[Dependency])
    val task = SourcegenGenerationTasks.sourceGeneratorTask(
      config, discoverTask, SourcegenGenerationTasks.configTask(config), allDepsTask
    )

    assertEquals(task.name, "sourcegenGenerate")
  }

  test("prepareOutput removes files of the previous run") {
    val out = os.temp.dir()
    os.write(out / "classes" / "Deleted.class", "old", createFolders = true)
    os.write(out / "sources" / "Deleted.scala", "old", createFolders = true)
    os.write(out / "sourcegen-config.json", "old")
    val sources = SourcegenGenerationTasks.prepareOutput(out)
    assertEquals(sources, out / "sources")
    assertEquals(os.walk(out).toSeq, Seq(sources))
  }

  test("the config hash changes with the config and does not show secrets") {
    def hash(token: String, scalaVersion: String = "3.9.0") =
      SourcegenGenerationTasks.configHash(
        ResolvedModuleConfig(true, Seq.empty, "deder/sourcegen", None, "main", Map("token" -> token)),
        scalaVersion
      )
    assertEquals(hash("secret-1"), hash("secret-1"))
    assertNotEquals(hash("secret-1"), hash("secret-2"))
    assertNotEquals(hash("secret-1"), hash("secret-1", scalaVersion = "3.7.4"))
    assert(!hash("secret-1").contains("secret-1"))
  }
