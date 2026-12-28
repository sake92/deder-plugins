package example.greeter

import io.grpc.netty.shaded.io.grpc.netty.{NettyChannelBuilder, NettyServerBuilder}
import io.grpc.stub.StreamObserver
import scala.concurrent.{ExecutionContext, Future}

object GreeterImpl extends GreeterGrpc.Greeter {
  def sayHello(request: HelloRequest): Future[HelloReply] =
    Future.successful(HelloReply(s"Hello ${request.name}"))

  def sayHellos(request: HelloRequest, replies: StreamObserver[HelloReply]): Unit = {
    (1 to 3).foreach(i => replies.onNext(HelloReply(s"Hello ${request.name} $i")))
    replies.onCompleted()
  }
}

@main def run(): Unit = {
  val server = NettyServerBuilder
    .forPort(0)
    .addService(GreeterGrpc.bindService(GreeterImpl, ExecutionContext.global))
    .build()
    .start()
  val channel = NettyChannelBuilder.forAddress("localhost", server.getPort).usePlaintext().build()
  try {
    val client = GreeterGrpc.blockingStub(channel)
    println(client.sayHello(HelloRequest("ScalaPB")).message)
    client.sayHellos(HelloRequest("ScalaPB")).foreach(reply => println(reply.message))
  } finally {
    channel.shutdownNow()
    server.shutdownNow()
  }
}
