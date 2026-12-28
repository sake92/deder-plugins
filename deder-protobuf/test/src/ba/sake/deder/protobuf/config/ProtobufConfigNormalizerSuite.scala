package ba.sake.deder.protobuf.config

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Protobuf
import ba.sake.deder.protobuf.PluginSchema
import munit.FunSuite

class ProtobufConfigNormalizerSuite extends FunSuite {

  private def resolve(moduleId: String, kind: SourceSetKind, pkl: String): ResolvedModuleConfig = {
    val dir = if kind == SourceSetKind.Test then "test/" else ""
    ProtobufConfigNormalizer.normalize(
      moduleId = moduleId,
      sources = Seq(s"${dir}src"),
      resources = Seq(s"${dir}resources"),
      sourceSetKind = kind,
      config = PluginConfigEvaluator.evaluate(PluginSchema.file, pkl, classOf[Protobuf]).config
    )
  }

  test("default-like test modules fall back to test proto directories") {
    val resolved = resolve("consumer-test", SourceSetKind.Test, "")
    assertEquals(resolved.sourceSet.sourceDirs, Seq("test/protobuf", "test/proto"))
    assertEquals(resolved.sourceSet.includeGlobs, Seq("**/*.proto"))
    assertEquals(resolved.descriptor, None)
  }

  test("module settings win over defaults for test source sets") {
    val resolved = resolve(
      "consumer-test",
      SourceSetKind.Test,
      """config {
        |  defaults { builtins { new { name = "java" } } }
        |  modules { ["consumer-test"] { test { sourceDirs { "custom/test-proto" } } } }
        |}""".stripMargin
    )
    assertEquals(resolved.sourceSet.sourceDirs, Seq("custom/test-proto"))
    assertEquals(resolved.builtins.map(_.name), Seq("java"))
  }

  test("a module entry amends nested settings and adds targets, or replaces them with new Listing") {
    val pkl =
      """config {
        |  defaults {
        |    protoc { kind = "binary-maven"; dependency = "com.google.protobuf:protoc:4.33.0" }
        |    builtins { new { name = "java" } }
        |    main { env { ["A"] = "1" }; extraArgs { "--x" } }
        |  }
        |  modules {
        |    ["add"] {
        |      protoc { dependency = "com.google.protobuf:protoc:4.34.0" }
        |      builtins { new { name = "kotlin" } }
        |      main { env { ["B"] = "2" } }
        |      descriptor { includeSourceInfo = true }
        |    }
        |    ["replace"] { builtins = new Listing { new BuiltinLanguageTarget { name = "kotlin" } } }
        |  }
        |}""".stripMargin
    val add = resolve("add", SourceSetKind.Main, pkl)
    assertEquals(add.protoc.kind, "binary-maven")
    assertEquals(add.protoc.dependency, Some("com.google.protobuf:protoc:4.34.0"))
    assertEquals(add.builtins.map(_.name), Seq("java", "kotlin"))
    assertEquals(add.sourceSet.env, Map("A" -> "1", "B" -> "2"))
    assertEquals(add.sourceSet.extraArgs, Seq("--x"))
    assertEquals(add.descriptor, Some(ConfiguredDescriptor("descriptor-set.pb", true, true)))
    assertEquals(resolve("replace", SourceSetKind.Main, pkl).builtins.map(_.name), Seq("kotlin"))
  }

  test("plugin resolvers default system-path commands to protoc-gen-name") {
    val resolved =
      resolve("consumer", SourceSetKind.Main, """config { defaults { plugins { new { name = "grpc-java" } } } }""")
    assertEquals(resolved.plugins.map(_.resolver.command), Seq("protoc-gen-grpc-java"))
    assertEquals(resolved.protoc.command, "protoc")
  }
}
