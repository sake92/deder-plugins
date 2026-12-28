package ba.sake.deder.caliban

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Caliban

class CalibanSettingsSuite extends munit.FunSuite {

  private def config(text: String) =
    PluginConfigEvaluator.evaluate(PluginSchema.file, text, classOf[Caliban]).config

  test("defaults: a client in package caliban, from graphql/") {
    val settings = CalibanSettings.resolve("api", Seq("src"), config(""))
    assertEquals(settings.enabled, true)
    assertEquals(settings.calibanVersion, "3.2.1")
    assertEquals(settings.inputDirs, Seq("graphql"))
    assertEquals(settings.schemas, Seq.empty)
    assertEquals(settings.codegen.genType, "client")
    assertEquals(settings.codegen.packageName, "caliban")
    assertEquals(settings.codegen.clientName, None)
    assertEquals(settings.codegen.enableFmt, true)
  }

  test("modules with the Maven layout read src/main/graphql or src/test/graphql") {
    assertEquals(CalibanSettings.defaultInputDir(Seq("src/main/scala")), "src/main/graphql")
    assertEquals(CalibanSettings.defaultInputDir(Seq("src/test/scala")), "src/test/graphql")
    assertEquals(CalibanSettings.defaultInputDir(Seq("src")), "graphql")
  }

  test("schemas and module overrides replace the codegen fields they set") {
    val cfg = config(
      """config {
        |  defaults {
        |    packageName = "com.example.gql"
        |    scalarMappings { ["DateTime"] = "java.time.OffsetDateTime" }
        |    schemas {
        |      new { url = "https://api.example.com/graphql"; headers { ["Authorization"] = "Bearer x" } }
        |      new { file = "graphql/server.graphql"; genType = "schema"; addDerives = true }
        |    }
        |  }
        |  modules {
        |    ["other"] { calibanVersion = "3.1.0"; schemas = new Listing {}; packageName = "other.gql" }
        |  }
        |}
        |""".stripMargin
    )
    val api = CalibanSettings.resolve("api", Seq("src"), cfg)
    val Seq(remote, server) = api.schemas
    assertEquals(remote.url, Some("https://api.example.com/graphql"))
    assertEquals(remote.headers, Seq("Authorization" -> "Bearer x"))
    assertEquals(remote.codegen, api.codegen)
    assertEquals(remote.codegen.scalarMappings, Seq("DateTime" -> "java.time.OffsetDateTime"))
    assertEquals(server.file, Some("graphql/server.graphql"))
    assertEquals(server.codegen.genType, "schema")
    assertEquals(server.codegen.addDerives, true)
    assertEquals(server.codegen.packageName, "com.example.gql")
    assertEquals(server.codegen.scalarMappings, Seq("DateTime" -> "java.time.OffsetDateTime"))
    val other = CalibanSettings.resolve("other", Seq("src"), cfg)
    assertEquals(other.calibanVersion, "3.1.0")
    assertEquals(other.schemas, Seq.empty)
    assertEquals(other.codegen.packageName, "other.gql")
    assertEquals(other.codegen.scalarMappings, Seq("DateTime" -> "java.time.OffsetDateTime"))
  }

  test("module entries add to schemas and mappings, a schema's own mappings replace the module's") {
    val cfg = config(
      """config {
        |  defaults { scalarMappings { ["A"] = "a.A" }; schemas { new { file = "a.graphql" } } }
        |  modules {
        |    ["api"] {
        |      scalarMappings { ["B"] = "b.B" }
        |      schemas { new { file = "b.graphql"; scalarMappings { ["C"] = "c.C" }; imports { "x._" } } }
        |    }
        |  }
        |}""".stripMargin
    )
    val api = CalibanSettings.resolve("api", Seq("src"), cfg)
    assertEquals(api.codegen.scalarMappings, Seq("A" -> "a.A", "B" -> "b.B"))
    assertEquals(api.schemas.flatMap(_.file), Seq("a.graphql", "b.graphql"))
    assertEquals(api.schemas.head.codegen, api.codegen)
    assertEquals(api.schemas.last.codegen.scalarMappings, Seq("C" -> "c.C"))
    assertEquals(api.schemas.last.codegen.imports, Seq("x._"))
  }

  test("a schema needs either file or url") {
    val error = intercept[IllegalArgumentException] {
      CalibanSettings.resolve("api", Seq("src"), config("""config { defaults { schemas { new {} } } }"""))
    }
    assert(error.getMessage.contains("either file or url"), error.getMessage)
  }
}
