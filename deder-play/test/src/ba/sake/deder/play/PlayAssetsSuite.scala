package ba.sake.deder.play

class PlayAssetsSuite extends munit.FunSuite {

  private val tmp = FunFixture[os.Path](_ => os.temp.dir(prefix = "deder-play"), os.remove.all(_))

  tmp.test("assets are copied to public/, without hidden files") { dir =>
    os.write(dir / "public" / "css" / "main.css", "body {}", createFolders = true)
    os.write(dir / "public" / ".DS_Store", "")
    os.write(dir / "static" / "logo.svg", "<svg/>", createFolders = true)
    val count = PlayAssets.copy(Seq(dir / "public", dir / "static", dir / "missing"), dir / "out")
    assertEquals(count, 2)
    assertEquals(os.read(dir / "out" / "public" / "css" / "main.css"), "body {}")
    assert(os.exists(dir / "out" / "public" / "logo.svg"))
  }

  tmp.test("the same path in two directories is an error") { dir =>
    os.write(dir / "a" / "main.css", "", createFolders = true)
    os.write(dir / "b" / "main.css", "", createFolders = true)
    val error = intercept[RuntimeException](PlayAssets.copy(Seq(dir / "a", dir / "b"), dir / "out"))
    assert(error.getMessage.contains("public/main.css"), error.getMessage)
  }
}
