package example;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CalcTest {
  @Test
  void absOfNegative() {
    assertEquals(3, Calc.abs(-3));
  }
}
