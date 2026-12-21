package example

object Grades {
  def grade(score: Int): String =
    if score >= 90 then "A"
    else if score >= 75 then "B"
    else "C"

  def describe(score: Int): String =
    s"${Names.label(score)}: ${grade(score)}"

  // not called by the tests
  def unused(score: Int): Int = score * 2
}
