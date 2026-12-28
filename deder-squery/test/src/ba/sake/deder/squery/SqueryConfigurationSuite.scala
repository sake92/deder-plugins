package ba.sake.deder.squery

import ba.sake.deder.plugins.Squery
import munit.FunSuite

import java.util.{List as JList, Map as JMap}

class SqueryConfigurationSuite extends FunSuite {
  private def defaults = new Squery.ModuleDefaults(
    true,
    "jdbc:h2:mem:default",
    JList.of("com.h2database:h2:2.5.252"),
    JMap.of("PUBLIC", "example"),
    "camelcase",
    "camelcase",
    "Row",
    "Dao",
    JList.of(),
    JList.of(),
    JList.of(),
    "none",
    "0.13.0"
  )

  test("module overrides replace configured collections and inherit other defaults") {
    val overrideConfig = new Squery.ModuleOverride(
      null,
      "jdbc:h2:mem:other",
      JList.of(),
      JMap.of("OTHER", "custom"),
      null,
      null,
      null,
      null,
      null,
      JList.of("OTHER\\.ACTOR"),
      null,
      null,
      null
    )
    val config = new Squery.SqueryPluginConfig(defaults, JMap.of("other", overrideConfig))

    val resolved = SqueryConfigNormalizer.normalize("other", config)
    assertEquals(resolved.jdbcUrl, "jdbc:h2:mem:other")
    assertEquals(resolved.jdbcDeps, Seq.empty)
    assertEquals(resolved.schemaMappings, Seq("OTHER" -> "custom"))
    assertEquals(resolved.includeTables, Seq("OTHER\\.ACTOR"))
    assertEquals(resolved.rowTypeSuffix, "Row")
    assertEquals(resolved.newtypes, "none")
    assertEquals(resolved.squeryVersion, "0.13.0")
    assertEquals(SqueryConfigNormalizer.normalize("default", config).jdbcDeps, Seq("com.h2database:h2:2.5.252"))
  }

  private def overrideWith(newtypes: String): Squery.ModuleOverride = new Squery.ModuleOverride(
    null,
    null,
    null,
    null,
    null,
    null,
    null,
    null,
    null,
    null,
    null,
    newtypes,
    null
  )

  test("newtypes inherits defaults and allows a module to select either mode") {
    for (defaultMode <- Seq("none", "iron"); overrideMode <- Seq(null, "none", "iron")) {
      val moduleDefaults = defaults.withNewtypes(defaultMode)
      val config = new Squery.SqueryPluginConfig(moduleDefaults, JMap.of("app", overrideWith(overrideMode)))

      val inherited = SqueryConfigNormalizer.normalize("other", config)
      assertEquals(inherited.newtypes, defaultMode)
      val resolved = SqueryConfigNormalizer.normalize("app", config)
      val expected = Option(overrideMode).getOrElse(defaultMode)
      assertEquals(resolved.newtypes, expected)
      val args = SqueryGenerationTask.arguments(resolved, os.Path("/tmp/generated"))
      assertEquals(args.sliding(2).filter(_.head == "--newtypes").map(_.last).toSeq, Seq(expected))
    }
  }

  test("CLI arguments preserve ordered repeated values and default to all tables") {
    val config = SqueryConfigNormalizer.normalize(
      "app",
      new Squery.SqueryPluginConfig(defaults, JMap.of())
    ).copy(
      typeMappingRules = Seq(".*_id|UUID|java.util.UUID", "name|VARCHAR|String"),
      excludeTables = Seq("PUBLIC\\.AUDIT_LOG")
    )

    val args = SqueryGenerationTask.arguments(config, os.Path("/tmp/generated"))
    assertEquals(args.sliding(2).filter(_.head == "--typeMappingRule").map(_.last).toSeq, config.typeMappingRules)
    assert(args.contains("PUBLIC:example"))
    assertEquals(args.sliding(2).filter(_.head == "--newtypes").map(_.last).toSeq, Seq("none"))
    assertEquals(args.sliding(2).filter(_.head == "--includeTables").map(_.last).toSeq, Seq(".*"))
    assertEquals(args.sliding(2).filter(_.head == "--excludeTables").map(_.last).toSeq, config.excludeTables)

    val legacyArgs = SqueryGenerationTask.arguments(config.copy(squeryVersion = "0.12.0"), os.Path("/tmp/generated"))
    assertEquals(legacyArgs.sliding(2).filter(_.head == "--newtypes").map(_.last).toSeq, Seq.empty)
  }

  test("arguments are quoted for a java argument file") {
    val url = """jdbc:h2:C:\db;INIT=RUN "a b"#c"""
    val args = Seq(s"-Dsquery.url=$url", "-XshowSettings:properties", "-version")
    val file = os.temp(args.map(SqueryGenerationTask.quoteArg).mkString("\n"))
    val java = os.Path(System.getProperty("java.home")) / "bin" / "java"
    val out = os.proc(java, s"@$file").call(mergeErrIntoOut = true).out.text()
    assert(out.contains(s"squery.url = $url"), out)
  }

  test("modules without a jdbcUrl or disabled ones generate nothing") {
    val resolved = SqueryConfigNormalizer.normalize("app", new Squery.SqueryPluginConfig(defaults, JMap.of()))
    assert(SqueryGenerationTask.shouldGenerate(resolved))
    assert(!SqueryGenerationTask.shouldGenerate(resolved.copy(jdbcUrl = "")))
    assert(!SqueryGenerationTask.shouldGenerate(resolved.copy(enabled = false)))
  }
}
