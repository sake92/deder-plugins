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

  test("disabled modules are skipped") {
    val reason = Openapi4sGenerationTask.skipReason("api", enabled = false, explicitInput = true, inputExists = true)
    assert(reason.exists(_.contains("disabled")))
  }
}
