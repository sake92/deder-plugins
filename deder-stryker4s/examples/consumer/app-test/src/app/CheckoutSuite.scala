package app

class CheckoutSuite extends munit.FunSuite {
  test("shipping is added to small orders") {
    assertEquals(Checkout.total(99), 104)
    assertEquals(Checkout.total(100), 100)
  }

  test("big orders") {
    assert(Checkout.isBig(1001))
    assert(!Checkout.isBig(1000))
  }
}
