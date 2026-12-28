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
    assertEquals(line.update("// Copyright 2020 Old\n// header\n//> using scala 3\n"), Some("// New\n\n//> using scala 3\n"))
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

  test("text that would start a nested block comment is rejected, but works in line comments") {
    assert(HeaderEditor(CommentStyle.Block, "See https://example.com/legal/*").isLeft)
    assert(HeaderEditor(CommentStyle.Line, "See https://example.com/legal/*").isRight)
  }

  test("keeps a leading comment that is not a header") {
    val blockComment = "/* Explains the algorithm.\n   Parses license files. */\nclass A\n"
    assertEquals(block.update(blockComment), Some(s"$blockHeader\n\n$blockComment"))
    val line = editor(CommentStyle.Line)
    val lineComment = "// Explains the algorithm\nclass A\n"
    assertEquals(line.update(lineComment), Some(s"${line.comment}\n\n$lineComment"))
  }

  test("replaces an old custom header that starts with the same line") {
    val old = editor(CommentStyle.Block, "ACME Corp\nInternal")
    val updated = editor(CommentStyle.Block, "ACME Corp\nConfidential")
    assertEquals(updated.update(s"${old.comment}\n\nclass A\n"), Some(s"${updated.comment}\n\nclass A\n"))
  }

  test("every built-in notice is recognized as a header, also without a copyright line") {
    for (id, notice) <- Licenses.builtIn; style <- CommentStyle.values do {
      val old = editor(style, notice.text)
      val updated = editor(style, "New")
      assertEquals(updated.update(s"${old.comment}\n\nclass A\n"), Some(s"${updated.comment}\n\nclass A\n"), id)
    }
  }

  test("keeps a byte order mark first") {
    val updated = block.update("\uFEFFclass A\n")
    assertEquals(updated, Some(s"\uFEFF$blockHeader\n\nclass A\n"))
    assertEquals(block.update(updated.get), None)
  }
}
