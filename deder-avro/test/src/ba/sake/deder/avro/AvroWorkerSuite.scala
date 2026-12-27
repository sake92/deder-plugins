package ba.sake.deder.avro

/** Runs [[AvroWorker]] in its own JVM, like the plugin does, with avrohugger from the test classpath. */
class AvroWorkerSuite extends munit.FunSuite {

  override val munitTimeout = scala.concurrent.duration.Duration(120, "s")

  private val tmp = FunFixture[os.Path](_ => os.temp.dir(prefix = "deder-avro"), os.remove.all(_))

  private val settings = AvroSettings(
    enabled = true,
    avrohuggerVersion = "2.19.0",
    inputDirs = Seq("avro"),
    format = "standard",
    namespaceMapping = Seq.empty,
    types = Seq.empty
  )

  private def runWorker(dir: os.Path, settings: AvroSettings): os.CommandResult = {
    val job = CodegenJob(CodegenJob.collectFiles(Seq(dir / "avro")), dir / "out", "3.9.0", settings)
    val file = dir / "job.properties"
    val writer = java.io.FileWriter(file.toIO)
    try job.toProperties.store(writer, null)
    finally writer.close()
    os.proc(
      os.Path(sys.props("java.home")) / "bin" / "java",
      "-cp",
      sys.props("java.class.path"),
      "ba.sake.deder.avro.AvroWorker",
      file
    ).call(cwd = dir, stdout = os.Pipe, stderr = os.Pipe, check = false)
  }

  private def generate(dir: os.Path, settings: AvroSettings): Map[String, String] = {
    val result = runWorker(dir, settings)
    assertEquals(result.exitCode, 0, result.err.text())
    os.walk(dir / "out").filter(os.isFile).map(p => p.relativeTo(dir / "out").toString -> os.read(p)).toMap
  }

  private def errorOf(result: os.CommandResult): String = {
    assertEquals(result.exitCode, 1)
    result.err.lines().find(_.startsWith(AvroWorker.ErrorPrefix)).getOrElse(fail(result.err.text()))
  }

  // Sorted by name, a file comes before the one with the type it uses
  private def writeSchemas(dir: os.Path): Unit = {
    os.write(
      dir / "avro" / "a-order.avsc",
      """{"type": "record", "name": "Order", "namespace": "shop", "fields": [
        |  {"name": "id", "type": {"type": "string", "logicalType": "uuid"}},
        |  {"name": "items", "type": {"type": "array", "items": "shop.Item"}},
        |  {"name": "status", "type": "shop.Status"},
        |  {"name": "note", "type": ["null", "string"], "default": null}
        |]}""".stripMargin,
      createFolders = true
    )
    os.write(
      dir / "avro" / "item.avsc",
      """{"type": "record", "name": "Item", "namespace": "shop", "fields": [{"name": "price", "type":
        |  {"type": "bytes", "logicalType": "decimal", "precision": 9, "scale": 2}}]}""".stripMargin
    )
    os.write(
      dir / "avro" / "status.avsc",
      """{"type": "enum", "name": "Status", "namespace": "shop", "symbols": ["OPEN", "PAID"]}"""
    )
  }

  tmp.test("standard: case classes from schemas that use each other's types") { dir =>
    writeSchemas(dir)
    val generated = generate(dir, settings)
    assertEquals(generated.keySet, Set("shop/Order.scala", "shop/Item.scala", "shop/Status.scala"))
    val order = generated("shop/Order.scala")
    assert(order.contains("package shop"), order)
    assert(
      order.contains(
        "case class Order(id: java.util.UUID, items: Seq[shop.Item], status: shop.Status.Value, note: Option[String] = None)"
      ),
      order
    )
    assert(generated("shop/Item.scala").contains("price: BigDecimal"))
  }

  tmp.test("specific: SpecificRecordBase classes and Java enums") { dir =>
    writeSchemas(dir)
    val generated = generate(dir, settings.copy(format = "specific"))
    assertEquals(generated.keySet, Set("shop/Order.scala", "shop/Item.scala", "shop/Status.java"))
    val order = generated("shop/Order.scala")
    assert(order.contains("extends org.apache.avro.specific.SpecificRecordBase"), order)
  }

  tmp.test("types and namespaces from the config") { dir =>
    writeSchemas(dir)
    val generated = generate(
      dir,
      settings.copy(
        namespaceMapping = Seq("shop" -> "com.example.model"),
        types = Seq(
          "arrayType" -> "ScalaVector",
          "decimalRoundingMode" -> "HALF_UP",
          "enumType" -> "Scala3Enum",
          "recordType" -> "ScalaCaseClassWithSchema"
        )
      )
    )
    val order = generated("com/example/model/Order.scala")
    assert(order.contains("package com.example.model"), order)
    assert(order.contains("items: Vector[com.example.model.Item]"), order)
    assert(order.contains("SCHEMA$"), order)
    val status = generated("com/example/model/Status.scala")
    assert(status.contains("enum Status"), status)
  }

  tmp.test("IDL files with imports, and protocols") { dir =>
    os.write(
      dir / "avro" / "a-main.avdl",
      """@namespace("idl")
        |protocol Main {
        |  import idl "shared.avdl";
        |  import idl "../common/country.avdl";
        |  record User { string name; idl.Address address; idl.Country country; union { int, string } key; }
        |}""".stripMargin,
      createFolders = true
    )
    os.write(
      dir / "avro" / "shared.avdl",
      """@namespace("idl")
        |protocol Shared {
        |  record Address { string city; }
        |}""".stripMargin
    )
    // An import from outside the input directories
    os.write(
      dir / "common" / "country.avdl",
      """@namespace("idl")
        |protocol Common {
        |  record Country { string code; }
        |}""".stripMargin,
      createFolders = true
    )
    os.write(
      dir / "avro" / "shapes.avpr",
      """{"protocol": "Shapes", "namespace": "proto", "messages": {}, "types": [
        |  {"type": "record", "name": "Circle", "fields": [{"name": "r", "type": "double"}]},
        |  {"type": "record", "name": "Square", "fields": [{"name": "a", "type": "double"}]}
        |]}""".stripMargin
    )
    val generated =
      generate(dir, settings.copy(types = Seq("protocolType" -> "ScalaADT", "unionType" -> "OptionScala3UnionType")))
    assertEquals(
      generated.keySet,
      Set("idl/User.scala", "idl/Address.scala", "idl/Country.scala", "proto/Shapes.scala")
    )
    assert(generated("idl/User.scala").contains("key: (Int| String)"), generated("idl/User.scala"))
    assert(generated("proto/Shapes.scala").contains("sealed trait Shapes"), generated("proto/Shapes.scala"))
  }

  tmp.test("an invalid file fails with its path") { dir =>
    writeSchemas(dir)
    val broken = dir / "avro" / "broken.avsc"
    os.write(broken, """{"type": "record", "name": "Broken", "fields": [""")
    assert(errorOf(runWorker(dir, settings)).contains(broken.toString))
    os.write.over(broken, """{"type": "record", "name": "Broken", "fields": [{"name": "x", "type": "Missing"}]}""")
    val error = errorOf(runWorker(dir, settings))
    assert(error.contains(broken.toString) && error.contains("Missing"), error)
    os.remove(broken)
    val idl = dir / "avro" / "broken.avdl"
    os.write(idl, "protocol Broken { record X { string } }")
    assert(errorOf(runWorker(dir, settings)).contains(idl.toString))
  }

  tmp.test("schema files that use each other's types fail instead of looping forever") { dir =>
    def schema(name: String, uses: String) =
      s"""{"type": "record", "name": "$name", "namespace": "x", "fields": [{"name": "f", "type": ["null", "x.$uses"]}]}"""
    os.write(dir / "avro" / "a.avsc", schema("A", "B"), createFolders = true)
    os.write(dir / "avro" / "b.avsc", schema("B", "A"))
    val error = errorOf(runWorker(dir, settings))
    assert(error.contains("use each other's types") && error.contains("a.avsc") && error.contains("b.avsc"), error)
  }

  tmp.test("Avro files are collected, other and hidden files are not") { dir =>
    val in = dir / "avro"
    Seq("a.avsc", "b.avdl", "c.avpr", "d.avro", "notes.md", ".hidden/e.avsc")
      .foreach(name => os.write(in / os.SubPath(name), "", createFolders = true))
    val names = CodegenJob.collectFiles(Seq(in, in, dir / "missing")).map(_.last)
    assertEquals(names, Seq("a.avsc", "b.avdl", "c.avpr", "d.avro"))
  }

  test("the worker gets the Scala library this plugin is compiled with") {
    assertEquals(AvroTasks.pluginScalaVersion, scala.util.Properties.versionNumberString)
  }
}
