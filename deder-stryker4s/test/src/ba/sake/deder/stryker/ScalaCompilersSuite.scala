package ba.sake.deder.stryker

class ScalaCompilersSuite extends munit.FunSuite {

  test("dialect follows the Scala version and -Xsource:3") {
    assertEquals(ScalaCompilers.dialect("3.9.0", Seq.empty), "scala3")
    assertEquals(ScalaCompilers.dialect("2.13.18", Seq.empty), "scala213")
    assertEquals(ScalaCompilers.dialect("2.13.18", Seq("-Xsource:3-cross")), "scala213source3")
    assertEquals(ScalaCompilers.dialect("2.12.21", Seq("-Xsource:3")), "scala212source3")
  }

  test("options that break mutated code or write files are dropped") {
    val options = Seq("-deprecation", "-Wunused:all", "-Werror", "-Xfatal-warnings", "-d", "/out", "--rewrite",
      "-no-indent", "-semanticdb-target", "/sdb", "-language:strictEquality", "-Xsource:3")
    assertEquals(
      ScalaCompilers.optionsForMutatedCode(options),
      Seq("-deprecation", "-language:strictEquality", "-Xsource:3")
    )
  }
}
