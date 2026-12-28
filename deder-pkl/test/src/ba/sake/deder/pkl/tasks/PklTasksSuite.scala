package ba.sake.deder.pkl.tasks

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Pkl

class PklTasksSuite extends munit.FunSuite {

  test("tasks use pkl-prefixed names") {
    val config = PluginConfigEvaluator.evaluate(PluginSchema.file, "", classOf[Pkl]).config
    val sourceFiles = PklTasks.sourceFilesTask(config)
    val javaHome = TaskBuilder[Option[os.Path]]("javaHome").build(_ => None)
    val javaCodegen = PklTasks.javaCodegenTask(config, sourceFiles, PklTasks.configTask(config), javaHome)
    val resources = PklTasks.javaCodegenResourcesTask(javaCodegen)
    assertEquals(
      Seq(sourceFiles.name, javaCodegen.name, resources.name),
      Seq("pklSourceFiles", "pklJavaCodegen", "pklJavaCodegenResources")
    )
  }
}
