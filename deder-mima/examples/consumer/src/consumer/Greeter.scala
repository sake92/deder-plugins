package consumer

class Greeter(name: String) {
  def greet(): String = s"Hello, $name!"
}

package internal {
  object Helpers {
    def shout(s: String): String = s.toUpperCase
  }
}
