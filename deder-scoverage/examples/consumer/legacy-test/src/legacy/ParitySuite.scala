package legacy

class ParitySuite extends munit.FunSuite {
  test("even") {
    assertEquals(Parity.describe(2), "even")
  }
}
