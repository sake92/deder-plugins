package legacy

object Parity {
  def describe(n: Int): String =
    if (n % 2 == 0) "even"
    else "odd"
}
