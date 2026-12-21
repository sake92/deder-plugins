package ba.sake.deder.pkl.codegen

class GeneratedOutputSuite extends munit.FunSuite {

  private val dirs = FunFixture[os.Path](
    setup = _ => os.temp.dir(prefix = "pkl-output"),
    teardown = dir => os.remove.all(dir)
  )

  dirs.test("normalizeProperties drops comment lines, including the timestamp") { dir =>
    val file = dir / "META-INF" / "x.properties"
    os.write(file, "#Java mappings for Pkl module `x`\n#Thu Dec 10 19:31:57 CET 2026\na=b\nc=d\n", createFolders = true)
    os.write(dir / "Keep.java", "#not a properties file\n")
    GeneratedOutput.normalizeProperties(dir)
    assertEquals(os.read(file), "a=b\nc=d\n")
    assertEquals(os.read(dir / "Keep.java"), "#not a properties file\n")
  }

  dirs.test("syncDir writes new and changed files, deletes stale ones, and leaves unchanged files alone") { dir =>
    val from = dir / "from"
    val to = dir / "to"
    os.write(from / "same.txt", "same", createFolders = true)
    os.write(from / "changed.txt", "new")
    os.write(from / "pkg" / "added.txt", "added", createFolders = true)
    os.write(to / "same.txt", "same", createFolders = true)
    os.write(to / "changed.txt", "old")
    os.write(to / "stale" / "gone.txt", "gone", createFolders = true)
    val oldTime = java.nio.file.attribute.FileTime.fromMillis(1_000_000L)
    java.nio.file.Files.setLastModifiedTime((to / "same.txt").toNIO, oldTime)

    val changes = GeneratedOutput.syncDir(from, to)

    assertEquals(changes, 3)
    assertEquals(
      os.walk(to).filter(os.isFile).map(_.relativeTo(to).toString).sorted,
      Seq("changed.txt", "pkg/added.txt", "same.txt")
    )
    assertEquals(os.read(to / "changed.txt"), "new")
    assertEquals(java.nio.file.Files.getLastModifiedTime((to / "same.txt").toNIO), oldTime)
    assert(!os.exists(to / "stale"))
    assertEquals(GeneratedOutput.syncDir(from, to), 0)
  }

  dirs.test("syncDir from a missing directory empties the target") { dir =>
    os.write(dir / "to" / "a.txt", "a", createFolders = true)
    GeneratedOutput.syncDir(dir / "missing", dir / "to")
    assert(os.isDir(dir / "to"))
    assertEquals(os.list(dir / "to"), IndexedSeq.empty)
  }
}
