package example

class PricesSuite extends munit.FunSuite {

  test("shipping is free for big orders") {
    assertEquals(Prices.shipping(150), 0)
    assertEquals(Prices.shipping(20), 5)
  }

  test("a valid product has a price and is in stock") {
    assert(Prices.isValid(1, 1))
    assert(!Prices.isValid(0, 1))
    assert(!Prices.isValid(1, 0))
  }

  test("expensive products") {
    assertEquals(Basket(List(10, 50, 51)).expensive.prices, List(51))
  }

  test("the test JVMs get the module's forkEnv") {
    assertEquals(sys.env.get("GREETING"), Some("Hello"))
  }
}
