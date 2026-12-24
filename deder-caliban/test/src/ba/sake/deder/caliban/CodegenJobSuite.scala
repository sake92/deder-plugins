package ba.sake.deder.caliban

import ba.sake.deder.plugin.Dependency
import scala.jdk.CollectionConverters.*

class CodegenJobSuite extends munit.FunSuite {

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
  private val settings =
    CalibanSettings(enabled = true, calibanVersion = "3.2.1", inputDirs = Seq("graphql"), codegen, schemas = Seq.empty)
  private val root = os.Path("/project/api")
  private val out = os.Path("/out")

  test("output paths follow the package and the client name, which defaults to the schema name") {
    assertEquals(CodegenJob.outputPath(out, CodegenJob.named(codegen, "Github")), out / "caliban" / "Github.scala")
    val api = CodegenJob.named(codegen.copy(packageName = "com.example", clientName = Some("Api")), "github")
    assertEquals(api.clientName, Some("Api"))
    assertEquals(CodegenJob.outputPath(out, api), out / "com" / "example" / "Api.scala")
    assertEquals(CodegenJob.outputPath(out, codegen.copy(splitFiles = true)), out / "caliban")
  }

  test("object names: valid names as is, like the sbt plugin, others made valid") {
    assertEquals(CodegenJob.objectName("github"), "github")
    assertEquals(CodegenJob.objectName("Github"), "Github")
    assertEquals(CodegenJob.objectName("my-api.v2"), "MyApiV2")
    assertEquals(CodegenJob.objectName("2024-schema"), "Client2024Schema")
    assertEquals(CodegenJob.objectName("---"), "Client")
  }

  test("a file with schema entries gets one job per entry, others one job with the module's codegen") {
    val serverCodegen = codegen.copy(genType = "schema", clientName = Some("ServerApi"))
    val withEntries = settings.copy(schemas =
      Seq(
        SchemaSettings(Some("graphql/server.graphql"), None, Seq.empty, None, None, serverCodegen),
        SchemaSettings(None, Some("https://api.example.com/graphql?x=1"), Seq("A" -> "b"), Some(false), None, codegen)
      )
    )
    val dir = root / "graphql"
    val jobs =
      CodegenJob.plan(withEntries, root, Seq(dir / "server.graphql" -> dir, dir / "Github.graphql" -> dir), out)
    assertEquals(
      jobs.map(j => (j.schemaPath, j.toPath, j.codegen.genType)),
      Seq(
        ((dir / "server.graphql").toString, out / "caliban" / "ServerApi.scala", "schema"),
        ((dir / "Github.graphql").toString, out / "caliban" / "Github.scala", "client"),
        ("https://api.example.com/graphql?x=1", out / "caliban" / "graphql.scala", "client")
      )
    )
    assertEquals(jobs.map(_.codegen.clientName), Seq(Some("ServerApi"), Some("Github"), Some("graphql")))
    assertEquals(jobs.last.headers, Seq("A" -> "b"))
    assertEquals(jobs.last.supportIsRepeatable, Some(false))
  }

  test("job files carry every setting, imports in order") {
    val job = CodegenJob(
      "/project/api/graphql/Github.graphql",
      out / "caliban" / "Github.scala",
      codegen.copy(
        imports = Seq("b.B", "a.A"),
        scalarMappings = Seq("DateTime" -> "java.time.Instant"),
        scalafmtPath = Some("conf/.scalafmt.conf"),
        effect = Some("cats.effect.IO")
      ),
      headers = Seq("Authorization" -> "Bearer x")
    )
    val props = job.toProperties(os.Path("/project")).asScala.toMap
    assertEquals(props("schemaPath"), "/project/api/graphql/Github.graphql")
    assertEquals(props("toPath"), "/out/caliban/Github.scala")
    assertEquals(props("genType"), "client")
    assertEquals(props("fmtPath"), "/project/conf/.scalafmt.conf")
    assertEquals(props("effect"), "cats.effect.IO")
    assertEquals(props("scalar.DateTime"), "java.time.Instant")
    assertEquals(props("header.Authorization"), "Bearer x")
    assertEquals(props.filter(_._1.startsWith("import.")).toSeq.sorted.map(_._2), Seq("b.B", "a.A"))
    assert(!props.contains("clientName"))
    assert(!props.contains("supportIsRepeatable"))
  }

  test("warnings for missing Caliban libraries and other versions") {
    def deps(declarations: String*) = declarations.map(Dependency(_, "3.9.0"))
    val clientJob = CodegenJob("a.graphql", out / "a.scala", codegen)
    val schemaJob = CodegenJob("b.graphql", out / "b.scala", codegen.copy(genType = "schema"))
    assertEquals(
      CalibanTasks.checkCalibanDependency(deps("com.github.ghostdogpr::caliban-client:3.2.1"), Seq(clientJob), "3.2.1"),
      Seq.empty
    )
    assert(
      CalibanTasks
        .checkCalibanDependency(deps("com.github.ghostdogpr::caliban-client:3.2.1"), Seq(schemaJob), "3.2.1")
        .exists(_.contains("::caliban:3.2.1"))
    )
    assertEquals(
      CalibanTasks.checkCalibanDependency(deps("com.github.ghostdogpr::caliban-quick:3.2.1"), Seq(schemaJob), "3.2.1"),
      Seq.empty
    )
    val warnings =
      CalibanTasks.checkCalibanDependency(deps("org.typelevel::cats-core:2.13.0"), Seq(clientJob), "3.2.1")
    assert(warnings.exists(_.contains("caliban-client")), warnings)
    assert(
      CalibanTasks
        .checkCalibanDependency(deps("com.github.ghostdogpr::caliban-client:3.1.0"), Seq(clientJob), "3.2.1")
        .exists(_.contains("3.1.0"))
    )
  }

  test("the worker's Scala library is the one the plugin is compiled with") {
    assertEquals(CalibanTasks.pluginScalaVersion, scala.util.Properties.versionNumberString)
  }
}
