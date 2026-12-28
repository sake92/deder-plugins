package example

object Prices {

  /** The tests don't check exactly 100, so the mutant `total > 100` survives. */
  def shipping(total: Int): Int =
    if total >= 100 then 0 else 5

  def isValid(price: Int, stock: Int): Boolean =
    price > 0 && stock > 0

  // Not tested: its mutants have no coverage
  def label(price: Int): String =
    if price == 0 then "free" else s"$price EUR"
}
