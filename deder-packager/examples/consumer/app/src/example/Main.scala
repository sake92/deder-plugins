package example

@main def run(args: String*): Unit = {
  val greeting = sys.props.getOrElse("greeting", "Hi")
  // os-lib comes from lib/, the core module from its JAR
  val conf = os.Path(sys.env("APP_CONF"), os.pwd)
  println(Greeting.greet(greeting, args.headOption.getOrElse("world")) + " " + os.read(conf).trim)
}
