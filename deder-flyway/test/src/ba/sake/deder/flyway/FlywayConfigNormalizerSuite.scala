package ba.sake.deder.flyway

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Flyway
import munit.FunSuite

class FlywayConfigNormalizerSuite extends FunSuite {
  private def config(modules: String): Flyway.FlywayPluginConfig =
    PluginConfigEvaluator
      .evaluate(
        PluginSchema.file,
        s"""config {
           |  defaults { url = "jdbc:h2:mem:default"; user = "sa"; password = "secret"; jdbcDeps { "com.h2database:h2:2.3.232" } }
           |  modules { $modules }
           |}""".stripMargin,
        classOf[Flyway]
      )
      .config

  test("defaults apply when module has no entry") {
    val resolved = FlywayConfigNormalizer.normalize("app", config(""))
    assertEquals(resolved.url, "jdbc:h2:mem:default")
    assertEquals(resolved.locations, Seq("classpath:db/migration"))
    assertEquals(resolved.cleanDisabled, true)
  }

  test("a module entry starts from defaults") {
    val cfg = config(
      """["app"] {
        |  url = "jdbc:h2:mem:other"
        |  locations = new Listing { "filesystem:sql"; " " }
        |  schemas { "PUBLIC" }
        |  cleanDisabled = false
        |}
        |["add"] { locations { "filesystem:sql" } }""".stripMargin
    )
    val resolved = FlywayConfigNormalizer.normalize("app", cfg)
    assertEquals(resolved.url, "jdbc:h2:mem:other")
    assertEquals(resolved.user, "sa")
    assertEquals(resolved.locations, Seq("filesystem:sql"))
    assertEquals(resolved.schemas, Seq("PUBLIC"))
    assertEquals(resolved.jdbcDeps, Seq("com.h2database:h2:2.3.232"))
    assertEquals(resolved.cleanDisabled, false)
    assertEquals(FlywayConfigNormalizer.normalize("other", cfg).url, "jdbc:h2:mem:default")
    assertEquals(
      FlywayConfigNormalizer.normalize("add", cfg).locations,
      Seq("classpath:db/migration", "filesystem:sql")
    )
  }

  test("module can be disabled") {
    assert(!FlywayConfigNormalizer.normalize("app", config("""["app"] { enabled = false }""")).enabled)
  }
}

class FlywayTasksSuite extends FunSuite {
  private val root = os.Path("/tmp/project")

  test("relative filesystem locations are resolved against the project root") {
    assertEquals(FlywayTasks.resolveLocation("filesystem:db/migration", root), "filesystem:/tmp/project/db/migration")
    assertEquals(FlywayTasks.resolveLocation("filesystem:/abs/sql", root), "filesystem:/abs/sql")
    assertEquals(FlywayTasks.resolveLocation("classpath:db/migration", root), "classpath:db/migration")
  }

  test("clean requires cleanDisabled = false and url is required") {
    val config = ResolvedFlywayConfig(true, "jdbc:h2:mem:x", "", "", Seq(), Seq(), Seq(), true)
    intercept[IllegalArgumentException](FlywayTasks.validate(config, "app", "clean"))
    FlywayTasks.validate(config, "app", "migrate")
    FlywayTasks.validate(config.copy(cleanDisabled = false), "app", "clean")
    intercept[IllegalArgumentException](FlywayTasks.validate(config.copy(url = ""), "app", "migrate"))
  }

  test("modules without a url or disabled ones are skipped, not failed") {
    val config = ResolvedFlywayConfig(true, "jdbc:h2:mem:x", "", "", Seq(), Seq(), Seq(), true)
    assertEquals(FlywayTasks.skipReason(config, "app"), None)
    assert(FlywayTasks.skipReason(config.copy(url = ""), "lib").exists(_.contains("no url")))
    assert(FlywayTasks.skipReason(config.copy(enabled = false), "app").exists(_.contains("disabled")))
  }
}
