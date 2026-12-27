package app

import example.Prices

object Checkout {
  def total(sum: Int): Int = sum + Prices.shipping(sum)

  def isBig(sum: Int): Boolean = sum > 1000
}
