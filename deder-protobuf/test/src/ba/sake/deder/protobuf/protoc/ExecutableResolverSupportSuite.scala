package ba.sake.deder.protobuf.protoc

import munit.FunSuite

class ExecutableResolverSupportSuite extends FunSuite {

  test("native binary declarations request only the platform's executable") {
    assertEquals(
      ExecutableResolverSupport.binaryDeclaration(
        "io.grpc:protoc-gen-grpc-java:1.85.1",
        PlatformClassifier("linux-x86_64", "exe")
      ),
      "io.grpc:protoc-gen-grpc-java:1.85.1,classifier=linux-x86_64,type=exe,ext=exe,intransitive"
    )
  }
}
