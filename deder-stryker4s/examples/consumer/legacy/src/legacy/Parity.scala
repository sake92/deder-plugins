package legacy

object Parity {
  def isEven(n: Int): Boolean = n % 2 == 0

  def evens(numbers: Numbers): Numbers = numbers.filter(isEven)
}

/** Has `filter` but no `filterNot`: that mutant doesn't compile. */
final class Numbers(val values: List[Int]) {
  def filter(keep: Int => Boolean): Numbers = new Numbers(values.filter(keep))
}
