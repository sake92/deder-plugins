package legacy

import org.scalatest.funsuite.AnyFunSuite

class ParitySpec extends AnyFunSuite {
  test("even numbers") {
    assert(Parity.isEven(2))
    assert(!Parity.isEven(3))
    assert(Parity.evens(new Numbers(List(1, 2, 3))).values == List(2))
  }
}
