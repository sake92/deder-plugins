package ba.sake.deder.header

class HeaderEditorSuite extends munit.FunSuite {

  private def editor(style: CommentStyle, text: String = "Copyright 2024 Jane\n\nSome license") =
    HeaderEditor(style, text).fold(e => fail(e), identity)

  private val block = editor(CommentStyle.Block)
  private val blockHeader =
    """/*
      | * Copyright 2024 Jane
      | *
      | * Some license
      | */""".stripMargin

  test("block comments mark empty lines without a trailing space") {
    assertEquals(block.comment, blockHeader)
  }

  test("line comments") {
    assertEquals(editor(CommentStyle.Line).comment, "// Copyright 2024 Jane\n//\n// Some license")
  }

  test("adds the header and a blank line before the code") {
    assertEquals(block.update("package a\n"), Some(s"$blockHeader\n\npackage a\n"))
  }

  test("a file that already starts with the header is unchanged") {
    assertEquals(block.update(s"$blockHeader\n\npackage a\n"), None)
    assertEquals(block.update(s"$blockHeader\npackage a\n"), None)
    assertEquals(block.update(blockHeader), None)
  }

  test("replaces an outdated block header") {
    val old = "/*\n * Copyright 2020 Jane\n */\n\n\npackage a\n"
    assertEquals(block.update(old), Some(s"$blockHeader\n\npackage a\n"))
  }

  test("keeps a leading Scaladoc comment") {
    val source = "/** Docs */\nobject A\n"
    assertEquals(block.update(source), Some(s"$blockHeader\n\n$source"))
  }

  test("replaces an outdated line header but keeps Scala CLI directives") {
    val line = editor(CommentStyle.Line, "New")
    assertEquals(line.update("// Old\n// header\n//> using scala 3\n"), Some("// New\n\n//> using scala 3\n"))
  }

  test("keeps the shebang line first") {
    assertEquals(
      block.update("#!/usr/bin/env -S scala-cli\nprintln(1)\n"),
      Some(s"#!/usr/bin/env -S scala-cli\n$blockHeader\n\nprintln(1)\n")
    )
  }

  test("keeps Windows line endings") {
    val updated = block.update("package a\r\nobject A\r\n").get
    assertEquals(updated, s"$blockHeader\n\npackage a\nobject A\n".replace("\n", "\r\n"))
    assertEquals(block.update(updated), None)
  }

  test("an empty file gets only the header") {
    assertEquals(block.update(""), Some(s"$blockHeader\n"))
    assertEquals(block.update(s"$blockHeader\n"), None)
  }

  test("text that would end a block comment is rejected") {
    assert(HeaderEditor(CommentStyle.Block, "a */ b").isLeft)
  }
}
