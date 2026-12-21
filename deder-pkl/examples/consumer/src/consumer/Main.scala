package consumer

import org.pkl.config.java.ConfigEvaluator
import org.pkl.core.ModuleSource

@main def main(): Unit = {
  val evaluator = ConfigEvaluator.preconfigured()
  try {
    val source = ModuleSource.text(
      """amends "modulepath:/AppConfig.pkl"
        |server { port = 9090 }
        |""".stripMargin
    )
    val config = evaluator.evaluate(source).as(classOf[AppConfig])
    println(s"App:      ${config.appName}")
    println(s"Server:   ${config.server.host}:${config.server.port}")
    println(s"Features: ${config.features}")
  } finally evaluator.close()
}
