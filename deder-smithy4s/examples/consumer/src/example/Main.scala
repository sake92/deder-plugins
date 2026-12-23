package example

import example.hello.{HelloOutput, HelloWorldService}

@main def run(): Unit =
  val output = HelloOutput("Hello, Smithy4s!")
  println(s"${HelloWorldService.id}: ${output.message}")
