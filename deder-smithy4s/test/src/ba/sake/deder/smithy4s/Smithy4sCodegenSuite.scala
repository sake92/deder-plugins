package ba.sake.deder.smithy4s

import ba.sake.deder.plugin.Dependency

class Smithy4sCodegenSuite extends munit.FunSuite {

  private val settings = Smithy4sSettings(
    enabled = true,
    smithy4sVersion = "0.19.14",
    inputDirs = Seq("smithy"),
    smithyDeps = Seq.empty,
    generateOpenApi = true,
    smithyLibrary = true,
    smithyBuild = None,
    transformers = Seq.empty,
    extraArgs = Seq.empty
  )
  private val out = os.Path("/out")

  test("generate arguments, with inputs last") {
    val args = Smithy4sCodegen.generateArgs(
      settings.copy(transformers = Seq("t1", "t2"), extraArgs = Seq("--no-default-repositories")),
      inputs = Seq(out / "meta.smithy", os.Path("/project/smithy")),
      sourceOut = out / "sources",
      resourceOut = out / "resources",
      localJars = Seq(os.Path("/cache/a.jar"), os.Path("/cache/b.jar")),
      smithyBuild = Some(os.Path("/project/smithy-build.json"))
    )
    assertEquals(
      args,
      Seq(
        "generate",
        "--output",
        "/out/sources",
        "--resource-output",
        "/out/resources",
        "--local-jars",
        "/cache/a.jar,/cache/b.jar",
        "--transformers",
        "t1,t2",
        "--smithy-build",
        "/project/smithy-build.json",
        "--no-default-repositories",
        "/out/meta.smithy",
        "/project/smithy"
      )
    )
  }

  test("OpenAPI specs and Smithy library resources can be skipped") {
    val args = Smithy4sCodegen.generateArgs(
      settings.copy(generateOpenApi = false, smithyLibrary = false),
      inputs = Seq(os.Path("/project/smithy")),
      sourceOut = out / "sources",
      resourceOut = out / "resources",
      localJars = Seq.empty,
      smithyBuild = None
    )
    assertEquals(
      args,
      Seq(
        "generate",
        "--output",
        "/out/sources",
        "--resource-output",
        "/out/resources",
        "--skip",
        "openapi",
        "--skip",
        "resource",
        "/project/smithy"
      )
    )
  }

  test("the wildcard argument is ? where the compiler accepts it") {
    assertEquals(Smithy4sCodegen.wildcardArgument("3.9.0", Seq.empty), "?")
    assertEquals(Smithy4sCodegen.wildcardArgument("3.3.7", Seq.empty), "?")
    assertEquals(Smithy4sCodegen.wildcardArgument("3.0.2", Seq.empty), "_")
    assertEquals(Smithy4sCodegen.wildcardArgument("3.0.2", Seq("-source", "future")), "?")
    assertEquals(Smithy4sCodegen.wildcardArgument("2.13.18", Seq.empty), "_")
    assertEquals(Smithy4sCodegen.wildcardArgument("2.13.18", Seq("-P:kind-projector:underscore-placeholders")), "?")
    assertEquals(Smithy4sCodegen.wildcardArgument("2.12.13", Seq("-P:kind-projector:underscore-placeholders")), "_")
    assertEquals(Smithy4sCodegen.wildcardArgument("2.12.20", Seq("-P:kind-projector:underscore-placeholders")), "?")
  }

  test("a warning when the module has no Smithy4s library or another version of it") {
    def deps(declarations: String*) = declarations.map(Dependency(_, "3.9.0"))
    assert(
      Smithy4sTasks
        .checkSmithy4sDependency(deps("org.typelevel::cats-core:2.13.0"), "0.19.14")
        .exists(_.contains("smithy4s-core"))
    )
    assertEquals(
      Smithy4sTasks.checkSmithy4sDependency(deps("com.disneystreaming.smithy4s::smithy4s-http4s:0.19.14"), "0.19.14"),
      None
    )
    assert(
      Smithy4sTasks
        .checkSmithy4sDependency(deps("com.disneystreaming.smithy4s::smithy4s-core:0.18.40"), "0.19.14")
        .exists(_.contains("0.18.40"))
    )
  }
}
