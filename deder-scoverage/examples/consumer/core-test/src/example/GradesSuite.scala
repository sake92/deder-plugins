package example

class GradesSuite extends munit.FunSuite {
  test("grades") {
    assertEquals(Grades.grade(95), "A")
    assertEquals(Grades.grade(80), "B")
    assertEquals(Grades.describe(80), "score 80: B")
  }
}
