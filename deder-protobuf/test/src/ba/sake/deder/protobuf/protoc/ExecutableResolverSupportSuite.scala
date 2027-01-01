package ba.sake.deder.protobuf.protoc

import munit.FunSuite

class ExecutableResolverSupportSuite extends FunSuite {

  test("native binary declarations request only the platform's executable") {
    assertEquals(
      ExecutableResolverSupport.binaryDeclaration(
        "io.grpc:protoc-gen-grpc-java:1.86.0",
        PlatformClassifier("linux-x86_64", "exe")
      ),
      "io.grpc:protoc-gen-grpc-java:1.86.0,classifier=linux-x86_64,type=exe,ext=exe,intransitive"
    )
  }

  test("the JVM wrapper keeps spaces, quotes and shell characters in its arguments") {
    assume(!scala.util.Properties.isWin, "the wrapper is a shell script")
    val workspace = os.temp.dir(prefix = "protobuf wrapper")
    val jvmArgs = Seq("-Dfoo=a b", "-Dbar=it's $HOME *")
    // stands in for java: prints each of its arguments on a line
    val java = workspace / "my jdk" / "java"
    os.write(java, "#!/bin/sh\nprintf '%s\\n' \"$@\"\n", perms = "rwxr-xr-x", createFolders = true)
    val jar = workspace / "some dir" / "gen.jar"

    val wrapper = ExecutableResolverSupport.createJvmWrapper(
      workspace = workspace / "tools",
      wrapperName = "protoc-gen-test",
      javaBin = java,
      classpath = Seq(jar),
      mainClass = "gen.Main$",
      jvmArgs = jvmArgs
    )

    assertEquals(
      os.proc(wrapper, "x y").call().out.lines(),
      jvmArgs ++ Seq("-cp", jar.toString, "gen.Main$", "x y")
    )
  }
}
