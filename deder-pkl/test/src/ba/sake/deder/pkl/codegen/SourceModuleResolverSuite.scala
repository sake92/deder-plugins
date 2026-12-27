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

  root.test("watched files include local files that are imported, amended, extended or read, also indirectly") { dir =>
    os.write.over(
      dir / "resources" / "App.pkl",
      """amends "../base/Base.pkl"
        |import "../common/A.pkl" as A
        |import "https://example.com/Remote.pkl"
        |import "@dep/Dep.pkl"
        |import "../common/Missing.pkl"
        |local all = import*("../globbed/*.pkl")
        |motd = read?("../common/motd.txt")
        |up = import(".../shared/Up.pkl")
        |""".stripMargin
    )
    os.write(dir / "base" / "Base.pkl", "", createFolders = true)
    os.write(dir / "common" / "A.pkl", """extends "sub/B.pkl"""", createFolders = true)
    os.write(dir / "common" / "sub" / "B.pkl", """import "../A.pkl"""", createFolders = true) // a cycle
    os.write(dir / "common" / "motd.txt", """import "Unrelated.pkl"""")
    os.write(dir / "common" / "Unrelated.pkl", "")
    os.write(dir / "globbed" / "G.pkl", "", createFolders = true)
    os.write(dir / "shared" / "Up.pkl", "", createFolders = true)
    assertEquals(
      SourceModuleResolver.watchedFiles(dir, Seq("resources/App.pkl")),
      Seq(
        dir / "base" / "Base.pkl",
        dir / "common" / "A.pkl",
        dir / "common" / "motd.txt",
        dir / "common" / "sub" / "B.pkl",
        dir / "globbed" / "G.pkl",
        dir / "resources" / "App.pkl",
        dir / "resources" / "Common.pkl",
        dir / "shared" / "Up.pkl"
      ).sorted
    )
  }

  root.test("watched files include the Pkl project and its local dependencies") { dir =>
    os.write(dir / "PklProject", "")
    os.write(
      dir / "PklProject.deps.json",
      """{ "resolvedDependencies": {
        |  "package://example.com/lib@1": { "type": "local", "uri": "projectpackage://example.com/lib@1.0.0", "path": "lib" }
        |} }""".stripMargin
    )
    os.write(dir / "lib" / "PklProject", "", createFolders = true)
    os.write(dir / "lib" / "nested" / "Lib.pkl", "", createFolders = true)
    assertEquals(
      SourceModuleResolver.watchedFiles(dir, Seq("other/Other.pkl")),
      Seq(
        dir / "PklProject",
        dir / "PklProject.deps.json",
        dir / "lib" / "PklProject",
        dir / "lib" / "nested" / "Lib.pkl",
        dir / "other" / "Other.pkl"
      ).sorted
    )
  }
}
