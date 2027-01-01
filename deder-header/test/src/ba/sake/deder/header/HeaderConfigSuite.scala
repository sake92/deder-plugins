package ba.sake.deder.header

import ba.sake.deder.plugin.PluginConfigEvaluator
import ba.sake.deder.plugins.Header

class HeaderConfigSuite extends munit.FunSuite {

  private def resolve(pkl: String, moduleId: String = "app"): ResolvedHeaderConfig = {
    val config = PluginConfigEvaluator.evaluate(PluginSchema.file, pkl, classOf[Header]).config
    HeaderConfigNormalizer.normalize(moduleId, config)
  }

  test("defaults") {
    val resolved = resolve("")
    assertEquals(resolved.enabled, true)
    assertEquals(resolved.commentStyle, CommentStyle.Block)
    assertEquals(resolved.excludes, Seq.empty)
    assertEquals(resolved.headerText, Left("set license or text"))
  }

  test("a module override wins over defaults") {
    val resolved = resolve(
      """config {
        |  defaults { license = "MIT"; copyrightOwner = "Jane"; commentStyle = "block" }
        |  modules { ["app"] { commentStyle = "line"; excludes = new Listing { "gen/**" } } }
        |}""".stripMargin
    )
    assertEquals(resolved.commentStyle, CommentStyle.Line)
    assertEquals(resolved.excludes, Seq("gen/**"))
    assertEquals(resolved.license, Some("MIT"))
    assertEquals(resolve("""config { modules { ["app"] { enabled = false } } }""").enabled, false)
  }

  test("a module entry starts from defaults: it adds to listings and can unset a field") {
    val pkl =
      """config {
        |  defaults { enabled = false; license = "MIT"; copyrightOwner = "Jane"; excludes { "gen/**" } }
        |  modules { ["app"] { enabled = true; copyrightOwner = null; excludes { "vendor/**" } }; ["same"] {} }
        |}""".stripMargin
    val app = resolve(pkl)
    assertEquals(app.enabled, true)
    assertEquals(app.license, Some("MIT"))
    assertEquals(app.copyrightOwner, None)
    assertEquals(app.excludes, Seq("gen/**", "vendor/**"))
    assertEquals(resolve(pkl, "same"), resolve(pkl, "not-listed"))
    assertEquals(resolve(pkl, "not-listed").enabled, false)
  }

  test("built-in notice with copyright line") {
    val text = resolve(
      """config { defaults { license = "Apache-2.0"; copyrightOwner = "Jane Doe"; copyrightYear = "2024" } }"""
    ).headerText.toOption.get
    assert(text.startsWith("Copyright 2024 Jane Doe\n\nLicensed under the Apache License, Version 2.0"), text)
  }

  test("every built-in notice renders") {
    Licenses.builtIn.keys.foreach { id =>
      val text = resolve(s"""config { defaults { license = "$id"; copyrightOwner = "Jane" } }""").headerText
      assert(text.exists(_.contains("Jane\n\n")), s"$id: $text")
    }
  }

  test("SPDX identifier, with or without an owner") {
    assertEquals(
      resolve("""config { defaults { license = "EPL-2.0"; spdx = true; copyrightOwner = "Jane" } }""").headerText,
      Right("Copyright Jane\n\nSPDX-License-Identifier: EPL-2.0")
    )
    assertEquals(
      resolve("""config { defaults { license = "EPL-2.0"; spdx = true } }""").headerText,
      Right("SPDX-License-Identifier: EPL-2.0")
    )
  }

  test("custom text takes precedence over the license") {
    val resolved = resolve(
      """config { defaults { license = "MIT"; text = "\n  Proprietary\n" } }"""
    )
    assertEquals(resolved.headerText, Right("  Proprietary"))
  }

  test("custom text keeps its indentation, without blank lines around it") {
    def headerText(text: String) = resolve(s"""config { defaults { license = "MIT"; text = "$text" } }""").headerText
    assertEquals(headerText("""  SPDX\n\n  Copyright\n"""), Right("  SPDX\n\n  Copyright"))
    assertEquals(headerText("""\r\n \t\n  SPDX\r\n"""), Right("  SPDX"))
    assert(headerText(""" \n """).exists(_.startsWith("Permission is hereby granted")))
  }

  test("config errors") {
    assert(resolve("""config { defaults { license = "EPL-2.0" } }""").headerText.left.exists(_.contains("spdx")))
    assertEquals(
      resolve("""config { defaults { license = "MIT"; copyrightYear = "2024" } }""").headerText,
      Left("copyrightYear needs copyrightOwner")
    )
  }
}
