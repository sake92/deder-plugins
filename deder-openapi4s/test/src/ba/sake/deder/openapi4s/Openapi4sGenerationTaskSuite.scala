package ba.sake.deder.openapi4s

class Openapi4sGenerationTaskSuite extends munit.FunSuite {

  test("modules without the default spec file are skipped") {
    val reason = Openapi4sGenerationTask.skipReason("lib", enabled = true, explicitInput = false, inputExists = false)
    assert(reason.exists(_.contains("no OpenAPI spec")))
    assertEquals(Openapi4sGenerationTask.skipReason("api", enabled = true, explicitInput = false, inputExists = true), None)
  }

  test("an explicitly configured input is never skipped, so a missing file fails the task") {
    assertEquals(Openapi4sGenerationTask.skipReason("api", enabled = true, explicitInput = true, inputExists = false), None)
  }

  test("http and https inputs are remote URLs, everything else is a local path") {
    assert(Openapi4sGenerationTask.isRemote("https://petstore3.swagger.io/api/v3/openapi.json"))
    assert(Openapi4sGenerationTask.isRemote("HTTP://localhost:8080/openapi.json"))
    assert(!Openapi4sGenerationTask.isRemote("src/main/resources/openapi.json"))
    assert(!Openapi4sGenerationTask.isRemote("/abs/openapi.json"))
    assert(!Openapi4sGenerationTask.isRemote("schemas"))
  }

  test("disabled modules are skipped") {
    val reason = Openapi4sGenerationTask.skipReason("api", enabled = false, explicitInput = true, inputExists = true)
    assert(reason.exists(_.contains("disabled")))
  }

  test("the input files are the spec, or the schemas in the input directory") {
    val root = os.temp.dir()
    os.write(root / "openapi.json", "{}")
    os.write(root / "schemas/nested/a.yaml", "", createFolders = true)
    os.write(root / "schemas/b.JSON", "{}")
    os.write(root / "schemas/Generated.scala", "")
    def files(input: String) = Openapi4sGenerationTask.inputFiles(root, input).map(_.relativeTo(root).toString).toSet
    assertEquals(files("openapi.json"), Set("openapi.json"))
    assertEquals(files("schemas"), Set("schemas/nested/a.yaml", "schemas/b.JSON"))
    assertEquals(files("missing.json"), Set.empty)
    assertEquals(files("https://example.com/openapi.json"), Set.empty)
  }
}
