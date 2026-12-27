package ba.sake.deder.avro

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Avro

class AvroSettingsSuite extends munit.FunSuite {

  private def config(text: String) =
    PluginConfigEvaluator.evaluate(PluginSchema.file, text, classOf[Avro]).config

  test("defaults") {
    assertEquals(
      AvroSettings.resolve("app", Seq("src"), config("")),
      AvroSettings(
        enabled = true,
        avrohuggerVersion = "2.19.0",
        inputDirs = Seq("avro"),
        format = "standard",
        namespaceMapping = Seq.empty,
        types = Seq.empty
      )
    )
  }

  test("modules with the Maven layout read src/main/avro or src/test/avro") {
    assertEquals(AvroSettings.defaultInputDir(Seq("src/main/scala")), "src/main/avro")
    assertEquals(AvroSettings.defaultInputDir(Seq("src/test/scala")), "src/test/avro")
    assertEquals(AvroSettings.defaultInputDir(Seq("src")), "avro")
    assertEquals(AvroSettings.defaultInputDir(Seq.empty), "avro")
  }

  test("a module override replaces the defaults, and types one by one") {
    val cfg = config(
      """config {
        |  defaults {
        |    namespaceMapping { ["com.example"] = "model" }
        |    types { arrayType = "ScalaVector"; decimalRoundingMode = "HALF_UP" }
        |  }
        |  modules {
        |    ["kafka"] {
        |      format = "specific"
        |      inputDirs = new Listing { "schemas" }
        |      namespaceMapping = new Mapping {}
        |      types { arrayType = "ScalaList"; enumType = "EnumAsScalaString" }
        |    }
        |    ["off"] { enabled = false }
        |  }
        |}
        |""".stripMargin
    )
    val kafka = AvroSettings.resolve("kafka", Seq("src"), cfg)
    assertEquals(kafka.format, "specific")
    assertEquals(kafka.inputDirs, Seq("schemas"))
    assertEquals(kafka.namespaceMapping, Seq.empty)
    assertEquals(
      kafka.types,
      Seq("arrayType" -> "ScalaList", "decimalRoundingMode" -> "HALF_UP", "enumType" -> "EnumAsScalaString")
    )
    val other = AvroSettings.resolve("other", Seq("src"), cfg)
    assertEquals(other.format, "standard")
    assertEquals(other.namespaceMapping, Seq("com.example" -> "model"))
    assertEquals(other.types, Seq("arrayType" -> "ScalaVector", "decimalRoundingMode" -> "HALF_UP"))
    assert(!AvroSettings.resolve("off", Seq("src"), cfg).enabled)
  }

  test("the specific format rejects enum types it does not support") {
    val cfg = config("""config { defaults { format = "specific"; types { enumType = "Scala3Enum" } } }""")
    val error = intercept[IllegalArgumentException](AvroSettings.resolve("app", Seq("src"), cfg))
    assert(error.getMessage.contains("Module app"), error.getMessage)
    assert(error.getMessage.contains("not Scala3Enum"), error.getMessage)
  }
}
