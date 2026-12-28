package example

/** Has `filter` but no `filterNot`, so the mutant that calls `filterNot` doesn't compile. Stryker4s leaves it out. */
final class Basket(val prices: List[Int]) {
  def filter(keep: Int => Boolean): Basket = Basket(prices.filter(keep))

  def expensive: Basket = this.filter(_ > 50)
}
