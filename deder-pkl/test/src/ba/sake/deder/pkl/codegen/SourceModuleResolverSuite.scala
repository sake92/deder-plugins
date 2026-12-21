package ba.sake.deder.pkl.codegen

class SourceModuleResolverSuite extends munit.FunSuite {

  private val root = FunFixture[os.Path](
    setup = _ => {
      val dir = os.temp.dir(prefix = "pkl-resolver")
      os.write(dir / "resources" / "App.pkl", "", createFolders = true)
      os.write(dir / "resources" / "Common.pkl", "")
      os.write(dir / "resources" / "notes.txt", "")
      os.write(dir / "resources" / "nested" / "Deep.pkl", "", createFolders = true)
      os.write(dir / "other" / "Other.pkl", "", createFolders = true)
      dir
    },
    teardown = dir => os.remove.all(dir)
  )

  root.test("a single-level glob matches only files directly in the directory") { dir =>
    assertEquals(
      SourceModuleResolver.resolve(dir, Seq("resources/*.pkl")),
      Seq(dir / "resources" / "App.pkl", dir / "resources" / "Common.pkl")
    )
  }

  root.test("** matches nested files") { dir =>
    assertEquals(
      SourceModuleResolver.resolve(dir, Seq("resources/**/*.pkl")),
      Seq(dir / "resources" / "nested" / "Deep.pkl")
    )
  }

  root.test("a plain path matches that file, and results are distinct and sorted") { dir =>
    assertEquals(
      SourceModuleResolver.resolve(dir, Seq("other/Other.pkl", "./resources/App.pkl", "resources/App.pkl")),
      Seq(dir / "other" / "Other.pkl", dir / "resources" / "App.pkl")
    )
  }

  root.test("patterns that match nothing are not an error") { dir =>
    assertEquals(SourceModuleResolver.resolve(dir, Seq("missing/*.pkl", "resources/Nope.pkl")), Seq.empty)
  }

  root.test("watched files include .pkl siblings of the matched modules") { dir =>
    assertEquals(
      SourceModuleResolver.watchedFiles(dir, Seq("resources/App.pkl")),
      Seq(dir / "resources" / "App.pkl", dir / "resources" / "Common.pkl")
    )
  }
}
