package ba.sake.deder.pkl.codegen

class PklReferencesSuite extends munit.FunSuite {

  private def refs(source: String): Seq[(String, Boolean)] =
    PklReferences.parse(source).map(r => (r.uri, r.isGlob))

  test("finds every kind of reference, also nested in expressions") {
    val source =
      """module app
        |extends "base.pkl"
        |import "a.pkl"
        |import* "mods/*.pkl" as mods
        |class C { x = import("b.pkl") }
        |function f(n) = if (n) read("c.txt") else read?("d.txt")
        |o { for (k, v in read*("*.json")) { [k] = import*("g/*.pkl") } }
        |""".stripMargin
    assertEquals(
      refs(source).toSet,
      Set(
        ("base.pkl", false),
        ("a.pkl", false),
        ("mods/*.pkl", true),
        ("b.pkl", false),
        ("c.txt", false),
        ("d.txt", false),
        ("*.json", true),
        ("g/*.pkl", true)
      )
    )
    assertEquals(refs("""amends "base.pkl""""), Seq(("base.pkl", false)))
  }

  test("ignores comments and strings that look like references") {
    val source =
      """// import "a.pkl"
        |/* read("b.txt") */
        |/// import "c.pkl"
        |x = #"import "d.pkl""#
        |""".stripMargin
    assertEquals(refs(source), Seq.empty)
  }

  test("skips a computed read, but not a constant one inside of it") {
    assertEquals(refs("""x = read("\(name).txt")"""), Seq.empty)
    assertEquals(refs("""x = read("\(read("name.txt").text).txt")"""), Seq(("name.txt", false)))
  }

  test("a syntax error is not a failure") {
    assertEquals(refs("""import "a.pkl" x = = {"""), Seq.empty)
  }
}
