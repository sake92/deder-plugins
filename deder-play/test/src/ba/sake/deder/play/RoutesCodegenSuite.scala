package ba.sake.deder.play

import ba.sake.deder.config.DederProject.CompileOrder
import ba.sake.deder.plugin.Dependency

class RoutesCodegenSuite extends munit.FunSuite {

  private val settings = PlaySettings(
    enabled = true,
    playVersion = "3.0.12",
    routesDirs = Seq("conf"),
    routesImports = Seq("controllers.Assets.Asset"),
    reverseRouter = true,
    jsReverseRouter = true,
    namespaceReverseRouter = false,
    assetsDirs = Seq("public")
  )

  /** The test classpath has play-routes-compiler: the isolated classloader loads it from there. */
  private val compilerClasspath =
    sys.props("java.class.path").split(java.io.File.pathSeparator).filter(_.nonEmpty).map(os.Path(_)).toSeq

  private val tmp = FunFixture[os.Path](_ => os.temp.dir(prefix = "deder-play"), os.remove.all(_))

  private def compile(dir: os.Path, settings: PlaySettings = settings): Seq[String] = {
    val out = dir / "out"
    RoutesCodegen
      .compile(compilerClasspath, RoutesCodegen.collectRoutes(Seq(dir / "conf")), out, settings)
      .map(_.relativeTo(out).toString)
      .sorted
  }

  tmp.test("routes and *.routes directly in the directories are collected") { dir =>
    val conf = dir / "conf"
    os.write(conf / "routes", "", createFolders = true)
    os.write(conf / "admin.routes", "")
    os.write(conf / ".hidden.routes", "")
    os.write(conf / "application.conf", "")
    os.write(conf / "sub" / "routes", "", createFolders = true)
    assertEquals(RoutesCodegen.collectRoutes(Seq(conf, dir / "missing")), Seq(conf / "admin.routes", conf / "routes"))
  }

  tmp.test("a routes file generates the router and the reverse routers") { dir =>
    os.write(
      dir / "conf" / "routes",
      "GET /hello/:name controllers.HomeController.hello(name: String)\n",
      createFolders = true
    )
    assertEquals(
      compile(dir),
      Seq(
        "controllers/ReverseRoutes.scala",
        "controllers/javascript/JavaScriptReverseRoutes.scala",
        "controllers/routes.java",
        "router/Routes.scala",
        "router/RoutesPrefix.scala"
      )
    )
    val router = os.read(dir / "out" / "router" / "Routes.scala")
    assert(router.contains("import _root_.controllers.Assets.Asset"), router)
  }

  tmp.test("reverse routers can be turned off or namespaced") { dir =>
    os.write(dir / "conf" / "admin.routes", "GET / controllers.Admin.index()\n", createFolders = true)
    assertEquals(
      compile(dir, settings.copy(namespaceReverseRouter = true, jsReverseRouter = false)),
      Seq(
        "admin/Routes.scala",
        "admin/RoutesPrefix.scala",
        "admin/controllers/ReverseRoutes.scala",
        "admin/controllers/routes.java"
      )
    )
    os.remove.all(dir / "out")
    assertEquals(
      compile(dir, settings.copy(reverseRouter = false)),
      Seq("admin/Routes.scala", "admin/RoutesPrefix.scala")
    )
  }

  tmp.test("errors of all files are reported, with file, line and column") { dir =>
    val conf = dir / "conf"
    os.write(
      conf / "a.routes",
      "GET / controllers.Home.index()\nFETCH / controllers.Home.index()\n",
      createFolders = true
    )
    os.write(conf / "b.routes", "GET /:id controllers.Home.show()\n")
    val message = intercept[RoutesCodegenException](compile(dir)).getMessage
    val lines = message.linesIterator.toSeq
    assert(lines.exists(_.startsWith(s"${conf / "a.routes"}:2:1: ")), message)
    assert(lines.exists(_.startsWith(s"${conf / "b.routes"}:1:")), message)
  }

  tmp.test("routes files with the same name in two directories are an error") { dir =>
    os.write(dir / "conf" / "routes", "", createFolders = true)
    os.write(dir / "conf2" / "routes", "", createFolders = true)
    val files = RoutesCodegen.collectRoutes(Seq(dir / "conf", dir / "conf2"))
    val error = intercept[RoutesCodegenException] {
      RoutesCodegen.compile(compilerClasspath, files, dir / "out", settings)
    }
    assert(error.getMessage.contains("same name"), error.getMessage)
  }

  test("a warning when the module has no Play dependency") {
    def deps(declarations: String*) = declarations.map(Dependency(_, "3.9.0"))
    assert(
      PlayTasks.checkPlayDependency(deps("org.typelevel::cats-core:2.13.0"), "3.0.12").exists(_.contains("play-server"))
    )
    assertEquals(PlayTasks.checkPlayDependency(deps("org.playframework::play-guice:3.0.12"), "3.0.12"), None)
  }

  test("a warning when the reverse router needs another compile order") {
    assert(PlayTasks.checkCompileOrder(CompileOrder.JAVA_THEN_SCALA, settings).exists(_.contains("mixed")))
    assertEquals(PlayTasks.checkCompileOrder(CompileOrder.MIXED, settings), None)
    assertEquals(
      PlayTasks.checkCompileOrder(CompileOrder.JAVA_THEN_SCALA, settings.copy(reverseRouter = false)),
      None
    )
  }
}
