package example.greeter

import cats.effect.{IO, IOApp}
import fs2.Stream
import org.http4s.{Headers, HttpRoutes, Uri}
import org.http4s.client.Client

object GreeterImpl extends Greeter[IO] {
  def sayHello(request: HelloRequest, ctx: Headers): IO[HelloReply] =
    IO.pure(HelloReply(s"Hello ${request.name}"))

  def sayHellos(request: HelloRequest, ctx: Headers): Stream[IO, HelloReply] =
    Stream.range(1, 4).map(i => HelloReply(s"Hello ${request.name} $i"))
}

object Main extends IOApp.Simple {
  // Calls the routes in memory. Over the network, use a server and client with HTTP/2, e.g. Ember.
  private val routes: HttpRoutes[IO] = Greeter.toRoutes(GreeterImpl)
  private val greeter = Greeter.fromClient(Client.fromHttpApp(routes.orNotFound), Uri())

  def run: IO[Unit] =
    greeter.sayHello(HelloRequest("http4s-grpc"), Headers.empty).flatMap(reply => IO.println(reply.message)) *>
      greeter.sayHellos(HelloRequest("http4s-grpc"), Headers.empty).evalMap(reply => IO.println(reply.message)).compile.drain
}
