package example.greeter

import cats.effect.{IO, IOApp}
import fs2.Stream
import fs2.grpc.syntax.all.*
import io.grpc.Metadata
import io.grpc.netty.shaded.io.grpc.netty.{NettyChannelBuilder, NettyServerBuilder}

object GreeterImpl extends GreeterFs2Grpc[IO, Metadata] {
  def sayHello(request: HelloRequest, ctx: Metadata): IO[HelloReply] =
    IO.pure(HelloReply(s"Hello ${request.name}"))

  def sayHellos(request: HelloRequest, ctx: Metadata): Stream[IO, HelloReply] =
    Stream.range(1, 4).map(i => HelloReply(s"Hello ${request.name} $i"))
}

object Main extends IOApp.Simple {
  private val client = for {
    service <- GreeterFs2Grpc.bindServiceResource[IO](GreeterImpl)
    server <- NettyServerBuilder.forPort(0).addService(service).resource[IO].evalTap(server => IO(server.start()))
    channel <- NettyChannelBuilder.forAddress("localhost", server.getPort).usePlaintext().resource[IO]
    client <- GreeterFs2Grpc.stubResource[IO](channel)
  } yield client

  def run: IO[Unit] = client.use { greeter =>
    greeter.sayHello(HelloRequest("fs2-grpc"), Metadata()).flatMap(reply => IO.println(reply.message)) *>
      greeter.sayHellos(HelloRequest("fs2-grpc"), Metadata()).evalMap(reply => IO.println(reply.message)).compile.drain
  }
}
