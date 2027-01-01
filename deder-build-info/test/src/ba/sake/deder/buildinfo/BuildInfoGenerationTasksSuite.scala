package ba.sake.deder.buildinfo

import ba.sake.deder.plugin.{*, given}
import ba.sake.deder.plugins.Buildinfo
import ba.sake.tupson.JsonRW
import munit.FunSuite

import java.util.{List as JList, Map as JMap}
import scala.jdk.CollectionConverters.*

class BuildInfoGenerationTasksSuite extends FunSuite {

  test("generateScalaSource produces all always-on fields") {
    val config = ResolvedBuildInfoConfig(
      enabled = true,
      packageName = Some("com.example"),
      objectName = "BuildInfo",
      includeGitHash = false,
      includeTimestamp = false,
      extra = Map.empty,
      scalaVersion = Some("3.7.4")
    )

    val source = BuildInfoGenerationTasks.generateScalaSource(
      moduleName = "my-app",
      moduleVersion = "3.2.1",
      config = config
    )

    assert(source.contains("package com.example"))
    assert(source.contains("object BuildInfo {"))
    assert(source.contains("val moduleName: String = \"my-app\""))
    assert(source.contains("val moduleVersion: String = \"3.2.1\""))
    assert(source.contains("val scalaVersion: String = \"3.7.4\""))
    assert(source.contains("val javaVersion: String ="))
    assert(!source.contains("val gitHead"))
    assert(!source.contains("val builtAtMillis"))
    assert(source.contains("def toMap: Map[String, Any] ="))
  }

  test("generateScalaSource omits an unknown scalaVersion") {
    val config = ResolvedBuildInfoConfig(
      enabled = true,
      packageName = None,
      objectName = "BuildInfo",
      includeGitHash = false,
      includeTimestamp = false,
      extra = Map.empty,
      scalaVersion = None
    )

    val source = BuildInfoGenerationTasks.generateScalaSource(
      moduleName = "my-app",
      moduleVersion = "3.2.1",
      config = config
    )

    assert(!source.contains("package "))
    assert(!source.contains("scalaVersion"))
    assert(source.contains("object BuildInfo {"))
  }

  test("generateScalaSource includes opt-in fields when enabled") {
    val config = ResolvedBuildInfoConfig(
      enabled = true,
      packageName = None,
      objectName = "BuildInfo",
      includeGitHash = true,
      includeTimestamp = true,
      extra = Map.empty,
      scalaVersion = None
    )

    val gitHash = "abc123def"
    val timestamp = 1711123200000L

    val source = BuildInfoGenerationTasks.generateScalaSource(
      moduleName = "my-app",
      moduleVersion = "3.2.1",
      config = config,
      gitHash = Some(gitHash),
      timestamp = Some(timestamp)
    )

    assert(source.contains(s"val gitHead: String = \"$gitHash\""))
    assert(source.contains(s"val builtAtMillis: Long = ${timestamp}L"))
    assert(source.contains(s""""gitHead" -> gitHead"""))
    assert(source.contains(s""""builtAtMillis" -> builtAtMillis"""))
  }

  test("generateScalaSource includes extra values alphabetically") {
    val config = ResolvedBuildInfoConfig(
      enabled = true,
      packageName = None,
      objectName = "BuildInfo",
      includeGitHash = false,
      includeTimestamp = false,
      extra = Map("zebra" -> "z", "alpha" -> "a"),
      scalaVersion = None
    )

    val source = BuildInfoGenerationTasks.generateScalaSource(
      moduleName = "my-app",
      moduleVersion = "3.2.1",
      config = config
    )

    assert(source.contains("val alpha: String = \"a\""))
    assert(source.contains("val zebra: String = \"z\""))

    val alphaIndex = source.indexOf("val alpha")
    val zebraIndex = source.indexOf("val zebra")
    assert(alphaIndex < zebraIndex, "extra values should be sorted alphabetically")
  }

  test("generateScalaSource toMap includes all active keys") {
    val config = ResolvedBuildInfoConfig(
      enabled = true,
      packageName = None,
      objectName = "BuildInfo",
      includeGitHash = true,
      includeTimestamp = true,
      extra = Map("custom" -> "val"),
      scalaVersion = Some("3.7.4")
    )

    val source = BuildInfoGenerationTasks.generateScalaSource(
      moduleName = "my-app",
      moduleVersion = "3.2.1",
      config = config,
      gitHash = Some("abc"),
      timestamp = Some(123L)
    )

    assert(source.contains("\"moduleName\" -> moduleName"))
    assert(source.contains("\"moduleVersion\" -> moduleVersion"))
    assert(source.contains("\"scalaVersion\" -> scalaVersion"))
    assert(source.contains("\"javaVersion\" -> javaVersion"))
    assert(source.contains("\"gitHead\" -> gitHead"))
    assert(source.contains("\"builtAtMillis\" -> builtAtMillis"))
    assert(source.contains("\"custom\" -> custom"))
  }

  private val awkwardExtra = ResolvedBuildInfoConfig(
    enabled = true,
    packageName = Some("com.example"),
    objectName = "BuildInfo",
    includeGitHash = false,
    includeTimestamp = true,
    extra = Map("motd" -> "line1\nline2\t\"q\" \\u0041 $x", "build-number" -> "7", "type" -> "t", "class" -> "c"),
    scalaVersion = None
  )

  test("extra values are escaped, and keys that are not Scala names are in backticks") {
    val source = BuildInfoGenerationTasks.generateScalaSource("my-app", "1.0", awkwardExtra, timestamp = Some(5L))
    assert(source.contains("""val motd: String = "line1\nline2\t\"q\" \\u0041 $x""""), source)
    assert(source.contains("""val `build-number`: String = "7""""), source)
    assert(source.contains("""val `type`: String = "t""""), source)
    assert(source.contains(""""build-number" -> `build-number`"""), source)
  }

  test("a key that cannot be a Scala name is an error") {
    val config = awkwardExtra.copy(extra = Map("a`b" -> "x"))
    val error = intercept[IllegalArgumentException](BuildInfoGenerationTasks.generateScalaSource("m", "1.0", config))
    assert(error.getMessage.contains("a`b"), error.getMessage)
  }

  test("the Java source compiles and has all the values") {
    val source = BuildInfoGenerationTasks.generateJavaSource("my-app", "1.0", awkwardExtra, timestamp = Some(5L))
    val dir = os.temp.dir(prefix = "build-info")
    os.write(dir / "BuildInfo.java", source)
    val exitCode = javax.tools.ToolProvider.getSystemJavaCompiler
      .run(null, null, null, "-d", dir.toString, (dir / "BuildInfo.java").toString)
    assertEquals(exitCode, 0, source)
    val loader = java.net.URLClassLoader(Array(dir.toNIO.toUri.toURL))
    val clazz = loader.loadClass("com.example.BuildInfo")
    assertEquals(clazz.getField("moduleVersion").get(null), "1.0": Any)
    assertEquals(clazz.getField("motd").get(null), awkwardExtra.extra("motd"): Any)
    val map = clazz.getMethod("toMap").invoke(null).asInstanceOf[JMap[String, Object]]
    assertEquals(map.get("build-number"), "7": Any)
    assertEquals(map.get("class"), "c": Any)
    assertEquals(map.get("builtAtMillis"), 5L: Any)
  }

  test("the properties file has all the values, and no date") {
    val extra = awkwardExtra.extra ++ Map("a key: = #!" -> "š €", "#hash" -> " lead")
    val config = awkwardExtra.copy(extra = extra)
    def generate() = BuildInfoGenerationTasks.generateProperties("my-app", "1.0", config, Some("abc"), Some(5L))
    val text = generate()
    val loaded = java.util.Properties()
    // as an application loads it: InputStream means Latin-1
    loaded.load(java.io.ByteArrayInputStream(text.getBytes("ISO-8859-1")))
    val expected = extra ++ Map(
      "moduleName" -> "my-app",
      "moduleVersion" -> "1.0",
      "javaVersion" -> sys.props("java.version"),
      "gitHead" -> "abc",
      "builtAtMillis" -> "5"
    )
    assertEquals(loaded.asScala.toMap, expected)
    val comments = text.linesIterator.filter(_.startsWith("#")).toSeq
    assertEquals(comments, Seq("# Generated by deder-build-info. DO NOT EDIT."))
    assertEquals(generate(), text)
  }

  test("task name is buildInfoGenerate") {
    given JsonRW[ArtifactCoordinates] =
      JsonRW[String].bimap(version => ArtifactCoordinates("g", "a", version))(_.version)
    val config = new Buildinfo.BuildInfoPluginConfig(
      new Buildinfo.ModuleConfig(true, null, "BuildInfo", false, false, JMap.of(), true, null),
      JMap.of()
    )
    val task = BuildInfoGenerationTasks.sourceGeneratorTask(
      config,
      TaskBuilder[Option[ArtifactCoordinates]]("publishCoordinates").build(_ => None),
      BuildInfoGenerationTasks.configTask(config)
    )

    assertEquals(task.name, "buildInfoGenerate")
  }

  test("an extra key replaces the built-in one with the same name") {
    val config = awkwardExtra.copy(extra = Map("moduleVersion" -> "9.9", "builtAtMillis" -> "now"))
    val scala = BuildInfoGenerationTasks.generateScalaSource("app", "1.0", config, timestamp = Some(5L))
    val java = BuildInfoGenerationTasks.generateJavaSource("app", "1.0", config, timestamp = Some(5L))
    for source <- Seq(scala, java) do {
      assertEquals(source.linesIterator.count(l => l.contains(" moduleVersion") && l.contains("String")), 1, source)
      assert(source.contains("\"9.9\"") && !source.contains("\"1.0\"") && !source.contains("5L"), source)
    }
  }
}
