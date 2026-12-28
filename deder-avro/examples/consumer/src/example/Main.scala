package example

import example.shapes.{Circle, Color}
import example.shop.{Customer, Order}
import java.util.UUID

@main def Main(): Unit = {
  println(Order(UUID(0, 42), Customer("Ana", Seq("vip")), BigDecimal("9.90"), reference = "PO-7"))
  println(Circle(1.5, Color.GREEN))
}
