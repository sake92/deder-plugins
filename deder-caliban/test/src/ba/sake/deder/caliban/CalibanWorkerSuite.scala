package ba.sake.deder.caliban

/** Runs [[CalibanWorker]] in its own JVM, like the plugin does, with caliban-codegen from the test classpath. */
class CalibanWorkerSuite extends munit.FunSuite {

  override val munitTimeout = scala.concurrent.duration.Duration(120, "s")

  private val tmp = FunFixture[os.Path](_ => os.temp.dir(prefix = "deder-caliban"), os.remove.all(_))

  private val schema =
    """scalar DateTime
      |type Query {
      |  user(id: ID!): User
      |}
      |type User {
      |  id: ID!
      |  name: String!
      |  createdAt: DateTime
      |}
      |""".stripMargin

  private val codegen = CodegenSettings(
    genType = "client",
    packageName = "com.example.gql",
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
    scalarMappings = Seq("DateTime" -> "java.time.OffsetDateTime"),
    imports = Seq("java.util.UUID"),
    // scalafmt would be downloaded
    enableFmt = false,
    scalafmtPath = None
  )

  private def runWorker(dir: os.Path, jobs: CodegenJob*): os.CommandResult = {
    val jobFiles = jobs.zipWithIndex.map { (job, i) =>
      os.makeDir.all(job.toPath / os.up)
      val file = dir / s"job-$i.properties"
      val writer = java.io.FileWriter(file.toIO)
      try job.toProperties(dir).store(writer, null)
      finally writer.close()
      file
    }
    os.proc(
      os.Path(sys.props("java.home")) / "bin" / "java",
      "-cp",
      sys.props("java.class.path"),
      "ba.sake.deder.caliban.CalibanWorker",
      jobFiles
    ).call(cwd = dir, stdout = os.Pipe, stderr = os.Pipe, check = false)
  }

  tmp.test("generates a client and schema types") { dir =>
    os.write(dir / "Users.graphql", schema)
    val client = CodegenJob(
      (dir / "Users.graphql").toString,
      dir / "out" / "com" / "example" / "gql" / "Users.scala",
      codegen.copy(clientName = Some("Users"))
    )
    val server = CodegenJob(
      (dir / "Users.graphql").toString,
      dir / "out" / "com" / "example" / "gql" / "UsersApi.scala",
      codegen.copy(genType = "schema", clientName = Some("UsersApi"))
    )
    val result = runWorker(dir, client, server)
    assertEquals(result.exitCode, 0, result.err.text())
    assertEquals(result.out.lines().map(os.Path(_)), Seq(client.toPath, server.toPath))
    val clientCode = os.read(client.toPath)
    assert(clientCode.contains("package com.example.gql"), clientCode)
    assert(clientCode.contains("object Users"), clientCode)
    assert(clientCode.contains("import java.util.UUID"), clientCode)
    assert(clientCode.contains("java.time.OffsetDateTime"), clientCode)
    val serverCode = os.read(server.toPath)
    assert(serverCode.contains("object Types"), serverCode)
    assert(serverCode.contains("object Operations"), serverCode)
    assert(serverCode.contains("final case class User( id : ID"), serverCode)
  }

  tmp.test("an invalid schema fails with the parser's message") { dir =>
    os.write(dir / "Broken.graphql", "type Query {\n  user(: User\n}\n")
    val job = CodegenJob((dir / "Broken.graphql").toString, dir / "out" / "Broken.scala", codegen)
    val result = runWorker(dir, job)
    assertEquals(result.exitCode, 1)
    assert(result.err.lines().exists(_.startsWith(CalibanWorker.ErrorPrefix)), result.err.text())
  }
}
