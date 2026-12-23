package example

@main def run(args: String*): Unit = {
  val greeting = sys.props.getOrElse("greeting", "Hi")
  // os-lib comes from lib/, the core module from its JAR
  val conf = os.Path(sys.env("APP_CONF"), os.pwd)
  println(Greeting.greet(greeting, args.headOption.getOrElse("world")) + " " + os.read(conf).trim)
}

// a second main class, with its own launcher (extraLaunchers)
@main def upper(args: String*): Unit = {
  // upper.txt is in the JAR and in conf/, which extraClasspath puts first on the classpath
  val note = scala.io.Source.fromResource("upper.txt").mkString.trim
  println(Greeting.greet("Hello", args.headOption.getOrElse("world")).toUpperCase + " " + note)
}
