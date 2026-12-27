package example.greeter

import org.apache.pekko.NotUsed
import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.grpc.GrpcClientSettings
import org.apache.pekko.http.scaladsl.Http
import org.apache.pekko.stream.scaladsl.Source
import scala.concurrent.{Await, ExecutionContext, Future}
import scala.concurrent.duration.*

object GreeterImpl extends Greeter {
  def sayHello(request: HelloRequest): Future[HelloReply] =
    Future.successful(HelloReply(s"Hello ${request.name}"))

  def sayHellos(request: HelloRequest): Source[HelloReply, NotUsed] =
    Source(1 to 3).map(i => HelloReply(s"Hello ${request.name} $i"))
}

@main def run(): Unit = {
  given system: ActorSystem = ActorSystem("greeter")
  given ExecutionContext = system.dispatcher
  val calls = for {
    server <- Http().newServerAt("localhost", 0).bind(GreeterHandler(GreeterImpl))
    client = GreeterClient(GrpcClientSettings.connectToServiceAt("localhost", server.localAddress.getPort).withTls(false))
    reply <- client.sayHello(HelloRequest("Pekko gRPC"))
    _ = println(reply.message)
    _ <- client.sayHellos(HelloRequest("Pekko gRPC")).runForeach(reply => println(reply.message))
  } yield ()
  try Await.result(calls, 30.seconds)
  finally Await.result(system.terminate(), 30.seconds)
}
