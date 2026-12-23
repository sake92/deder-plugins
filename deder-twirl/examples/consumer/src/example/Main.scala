package example

@main def Main(): Unit = {
  println(views.html.index("Twirl example", Seq("one", "<two>", "three")).body)
  println(views.txt.greeting("Deder").body)
}
