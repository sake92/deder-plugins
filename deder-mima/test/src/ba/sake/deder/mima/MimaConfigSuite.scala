package ba.sake.deder.mima

import ba.sake.deder.plugin.ArtifactCoordinates
import ba.sake.deder.plugins.Mima
import java.util.{List as JList, Map as JMap}

class MimaConfigSuite extends munit.FunSuite {

  private val filter = new Mima.ProblemFilter("MissingClassProblem", "lib.internal.*")

  private val defaults = new Mima.ModuleDefaults(
    true,
    JList.of("1.0.0"),
    JList.of(),
    Mima.CheckDirection.BACKWARD,
    JList.of(filter),
    JMap.of(),
    JMap.of(),
    JList.of(),
    false
  )

  private val emptyOverride = new Mima.ModuleOverride(null, null, null, null, null, null, null, null, null)

  test("modules without overrides use defaults") {
    val resolved = MimaConfigNormalizer.normalize("lib", new Mima.MimaPluginConfig(defaults, JMap.of()))
    assertEquals(resolved.enabled, true)
    assertEquals(resolved.previousVersions, Seq("1.0.0"))
    assertEquals(resolved.checkDirection, Mima.CheckDirection.BACKWARD)
    assertEquals(resolved.binaryIssueFilters, Seq(ProblemFilterSpec("MissingClassProblem", "lib.internal.*")))
    assertEquals(resolved.checksBackward, true)
    assertEquals(resolved.checksForward, false)
  }

  test("module overrides shadow defaults") {
    val overrides = emptyOverride
      .withEnabled(false)
      .withPreviousVersions(JList.of("2.0.0", "2.1.0"))
      .withCheckDirection(Mima.CheckDirection.BOTH)
      .withBackwardIssueFilters(JMap.of("2.1.0", JList.of(filter)))
      .withReportSignatureProblems(true)
    val config = new Mima.MimaPluginConfig(defaults, JMap.of("lib", overrides))
    val resolved = MimaConfigNormalizer.normalize("lib", config)
    assertEquals(resolved.enabled, false)
    assertEquals(resolved.previousVersions, Seq("2.0.0", "2.1.0"))
    assertEquals(resolved.checksForward, true)
    assertEquals(resolved.backwardIssueFilters.keySet, Set("2.1.0"))
    assertEquals(resolved.reportSignatureProblems, true)
    assertEquals(MimaConfigNormalizer.normalize("other", config).previousVersions, Seq("1.0.0"))
  }

  test("previous artifacts are derived from pomSettings, which already carry the Scala suffix") {
    val resolved = MimaConfigNormalizer.normalize("lib", new Mima.MimaPluginConfig(defaults, JMap.of()))
    val pom = ArtifactCoordinates("com.example", "lib_3", "1.1.0")
    assertEquals(
      MimaTasks.previousDeclarations("lib", resolved, Some(pom)).map(d => (d.declaration, d.version)),
      Seq(("com.example:lib_3:1.0.0", "1.0.0"))
    )
    intercept[IllegalArgumentException](MimaTasks.previousDeclarations("lib", resolved, None))
  }

  test("explicit previous artifacts take precedence") {
    val config = new Mima.MimaPluginConfig(defaults.withPreviousArtifacts(JList.of("com.old::lib:0.9.0")), JMap.of())
    val resolved = MimaConfigNormalizer.normalize("lib", config)
    assertEquals(
      MimaTasks.previousDeclarations("lib", resolved, None).map(d => (d.declaration, d.version)),
      Seq(("com.old::lib:0.9.0", "0.9.0"))
    )
    assertEquals(MimaTasks.versionOf("com.old:lib_3:0.9.0,intransitive"), "0.9.0")
  }

  test("nothing to check without previous versions") {
    val resolved = MimaConfigNormalizer
      .normalize("lib", new Mima.MimaPluginConfig(defaults.withPreviousVersions(JList.of()), JMap.of()))
    assertEquals(MimaTasks.previousDeclarations("lib", resolved, None), Seq.empty)
  }

  test("unpublished modules are skipped") {
    val resolved = MimaConfigNormalizer.normalize("examples", new Mima.MimaPluginConfig(defaults, JMap.of()))
    assert(MimaTasks.skipReason("examples", resolved, published = false).exists(_.contains("not published")))
    assertEquals(MimaTasks.skipReason("examples", resolved, published = true), None)
  }

  test("disabled modules and modules without previous versions are skipped") {
    val disabled = MimaConfigNormalizer
      .normalize("lib", new Mima.MimaPluginConfig(defaults, JMap.of("lib", emptyOverride.withEnabled(false))))
    assert(MimaTasks.skipReason("lib", disabled, published = true).exists(_.contains("disabled")))
    val noVersions = MimaConfigNormalizer
      .normalize("lib", new Mima.MimaPluginConfig(defaults.withPreviousVersions(JList.of()), JMap.of()))
    assert(MimaTasks.skipReason("lib", noVersions, published = true).exists(_.contains("no previousVersions")))
  }
}
