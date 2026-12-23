package ba.sake.deder.packager

class DockerImageSuite extends munit.FunSuite {

  test("layers go from dependency JARs to module JARs to the rest, under the app directory, without the bundled runtime") {
    val dir = os.temp.dir()
    try {
      Seq("lib/dep-1.0.jar", "lib/app.jar", "bin/app", "bin/app.bat", "conf/application.ini", "jre/bin/java").foreach { f =>
        os.write(dir / os.RelPath(f), "", createFolders = true)
      }
      val layers = DockerImage.layers(dir, Set("app.jar"), "/opt/app")
      assertEquals(layers.map(_.name), Seq("dependencies", "modules", "application"))
      assertEquals(layers.map(_.files.map(_._2)), Seq(
        Seq("/opt/app/lib/dep-1.0.jar"),
        Seq("/opt/app/lib/app.jar"),
        Seq("/opt/app/bin/app", "/opt/app/bin/app.bat", "/opt/app/conf/application.ini")
      ))
    } finally os.remove.all(dir)
  }

  test("empty layers are left out") {
    val dir = os.temp.dir()
    try {
      os.write(dir / "lib" / "app.jar", "", createFolders = true)
      assertEquals(DockerImage.layers(dir, Set("app.jar"), "/opt/app").map(_.name), Seq("modules"))
    } finally os.remove.all(dir)
  }

  test("tags default to the version and latest") {
    assertEquals(DockerImage.tags(Seq.empty, Some("1.0.0")), Seq("1.0.0", "latest"))
    assertEquals(DockerImage.tags(Seq.empty, None), Seq("latest"))
    assertEquals(DockerImage.tags(Seq("edge"), Some("1.0.0")), Seq("edge"))
  }

  private val docker = ResolvedDockerConfig("base", "launcher", None, Seq.empty, Seq("linux/amd64"), Seq.empty, Seq.empty,
    Seq.empty, Map.empty, Map.empty, None, false)

  test("the launcher entrypoint runs bin/<name>, the java one runs java with an argument file") {
    assertEquals(DockerImage.entrypoint(docker, "/opt/app", "app"), Seq("/opt/app/bin/app"))
    assertEquals(DockerImage.entrypoint(docker.copy(entrypoint = "java"), "/opt/app", "app"),
      Seq("java", "@/opt/app/java.args"))
  }

  test("the java entrypoint's argument file has the launcher's options, classpath and main class") {
    val text = DockerImage.javaArgs("/opt/app", Seq("conf", "lib/app.jar", "lib/d.jar"), Seq("-Xmx1g"), "a.Main")
    assertEquals(text.linesIterator.toSeq.last, "a.Main")
    val parsed = RealJava.parse(text.stripSuffix("a.Main\n").replace(":", java.io.File.pathSeparator))
    assertEquals(parsed.classpath, Seq("/opt/app/conf", "/opt/app/lib/app.jar", "/opt/app/lib/d.jar"))
  }

  test("the argument file goes in the application layer") {
    val dir = os.temp.dir()
    try {
      os.write(dir / "bin" / "app", "", createFolders = true)
      val args = os.temp("")
      val layers = DockerImage.layers(dir, Set.empty, "/opt/app", Seq(args -> "/opt/app/java.args"))
      assertEquals(layers.map(l => l.name -> l.files.map(_._2)), Seq("application" -> Seq("/opt/app/bin/app", "/opt/app/java.args")))
    } finally os.remove.all(dir)
  }

  test("several platforms are only possible when pushing") {
    val both = Seq("linux/amd64", "linux/arm64")
    assertEquals(DockerImage.platforms(both, DockerImage.Target.Registry).map(p => s"${p.getOs}/${p.getArchitecture}"),
      both)
    val error = intercept[RuntimeException](DockerImage.platforms(both, DockerImage.Target.Daemon))
    assert(error.getMessage.contains("dockerImagePush"), error.getMessage)
    assertEquals(DockerImage.platforms(Seq("linux/arm64"), DockerImage.Target.Daemon).size, 1)
  }
}
