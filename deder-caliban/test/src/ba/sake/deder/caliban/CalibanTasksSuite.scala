package ba.sake.deder.caliban

class CalibanTasksSuite extends munit.FunSuite {

  private val codegen = CodegenSettings(
    genType = "client",
    packageName = "caliban",
    clientName = None,
    genView = false,
    splitFiles = false,
    extensibleEnums = false,
    excludeDeprecated = false,
    effect = None,
    abstractEffectType = false,
    preserveInputNames = false,
    addDerives = false,
    envForDerives = None,
    scalarMappings = Seq.empty,
    imports = Seq.empty,
    enableFmt = true,
    scalafmtPath = None
  )

  private def settings(schemas: SchemaSettings*) =
    CalibanSettings(enabled = true, calibanVersion = "3.3.1", inputDirs = Seq("graphql"), codegen, schemas)

  private def file(path: String) = SchemaSettings(Some(path), None, Seq.empty, None, None, codegen)

  test("the config hash changes with the config and does not show header values") {
    def hash(token: String, scalafmt: Int = 0) = {
      val url = SchemaSettings(None, Some("https://x/graphql"), Seq("Authorization" -> token), None, None, codegen)
      CalibanTasks.configHash(settings(url), scalafmt)
    }
    assertEquals(hash("Bearer secret-1"), hash("Bearer secret-1"))
    assertNotEquals(hash("Bearer secret-1"), hash("Bearer secret-2"))
    assertNotEquals(hash("Bearer secret-1"), hash("Bearer secret-1", scalafmt = 1))
    assert(!hash("Bearer secret-1").contains("secret-1"))
  }

  test("schema files outside of the input directories are used, and missing ones are an error") {
    val root = os.temp.dir(prefix = "caliban-schemas")
    os.write(root / "other" / "Outside.graphql", "type Query { a: Int }", createFolders = true)
    val outside = settings(file("other/Outside.graphql"), file("other/Outside.graphql"))
    assertEquals(CalibanTasks.configuredFiles(outside, root, "app"), Seq(root / "other" / "Outside.graphql"))
    val error = intercept[RuntimeException](CalibanTasks.configuredFiles(settings(file("other/Typo.graphql")), root, "app"))
    assert(error.getMessage.contains("other/Typo.graphql"), error.getMessage)
  }
}
