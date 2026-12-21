package example;

public class Calc {
  public static int abs(int n) {
    if (n < 0) {
      return -n;
    }
    return n;
  }

  // not called by the tests
  public static int twice(int n) {
    return n * 2;
  }
}
