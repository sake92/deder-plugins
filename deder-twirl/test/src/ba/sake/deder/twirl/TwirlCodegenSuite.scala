package ba.sake.deder.twirl

import ba.sake.deder.plugin.Dependency

class TwirlCodegenSuite extends munit.FunSuite {

  private val settings = TwirlSettings(
    enabled = true,
    twirlVersion = "2.0.9",
    inputDirs = Seq("twirl"),
    imports = Seq.empty,
    formats = TwirlSettings.defaultFormats,
    constructorAnnotations = Seq.empty
  )

  /** The test classpath has twirl-compiler: the isolated classloader loads it, and its Scala libraries, from there. */
  private val compilerClasspath =
    sys.props("java.class.path").split(java.io.File.pathSeparator).filter(_.nonEmpty).map(os.Path(_)).toSeq

  private val tmp = FunFixture[os.Path](_ => os.temp.dir(prefix = "deder-twirl"), os.remove.all(_))

  test("template extensions") {
    assertEquals(TwirlCodegen.templateExtension(os.Path("/t/index.scala.html")), Some("html"))
    assertEquals(TwirlCodegen.templateExtension(os.Path("/t/mail.scala.txt")), Some("txt"))
    assertEquals(TwirlCodegen.templateExtension(os.Path("/t/Main.scala")), None)
    assertEquals(TwirlCodegen.templateExtension(os.Path("/t/index.html")), None)
    assertEquals(TwirlCodegen.templateExtension(os.Path("/t/.scala.html")), None)
  }

  tmp.test("templates with a known format are collected, other and hidden files are not") { dir =>
    val in = dir / "twirl"
    os.write(in / "views" / "index.scala.html", "hi", createFolders = true)
    os.write(in / "views" / "mail.scala.txt", "hi")
    os.write(in / "views" / "data.scala.csv", "hi")
    os.write(in / "views" / "Helper.scala", "object Helper")
    os.write(in / ".hidden" / "x.scala.html", "hi", createFolders = true)
    val templates = TwirlCodegen.collectTemplates(Seq(in, dir / "missing"), settings.formats)
    assertEquals(templates.map(_.file.relativeTo(in).toString), Seq("views/index.scala.html", "views/mail.scala.txt"))
    assert(templates.forall(_.inputDir == in))
  }

  tmp.test("a template compiles to an object in its format package, Scala 3 code for Scala 3") { dir =>
    val in = dir / "twirl"
    os.write(
      in / "views" / "index.scala.html",
      """@(name: String, items: Seq[String])
        |<h1>Hello @name</h1>
        |@for(item <- items) { <li>@item</li> }
        |""".stripMargin,
      createFolders = true
    )
    val out = dir / "out"
    val templates = TwirlCodegen.collectTemplates(Seq(in), settings.formats)
    val generated = TwirlCodegen.compile(
      compilerClasspath,
      templates,
      out,
      settings.copy(imports = Seq("models.%format%._")),
      "3.9.0"
    )
    assertEquals(generated, Seq(out / "views" / "html" / "index.template.scala"))
    val code = os.read(generated.head)
    assert(code.contains("package views.html"), code)
    assert(code.contains("object index extends"), code)
    assert(code.contains("import _root_.play.twirl.api.TwirlFeatureImports.*"), code)
    assert(code.contains("import models.html._"), code)
    assert(code.contains("play.twirl.api.HtmlFormat"), code)
  }

  tmp.test("constructor annotations go on templates with a constructor") { dir =>
    val in = dir / "twirl"
    os.write(
      in / "greet.scala.html",
      "@this(greeting: String)\n@(name: String)\n@greeting @name\n",
      createFolders = true
    )
    val generated = TwirlCodegen.compile(
      compilerClasspath,
      TwirlCodegen.collectTemplates(Seq(in), settings.formats),
      dir / "out",
      settings.copy(constructorAnnotations = Seq("@javax.inject.Inject()")),
      "3.9.0"
    )
    val code = os.read(generated.head)
    assert(code.contains("class greet @javax.inject.Inject() /*1.6*/(greeting: String)"), code)
  }

  tmp.test("Scala 2 code for Scala 2 modules") { dir =>
    val in = dir / "twirl"
    os.write(in / "page.scala.txt", "@(n: Int)\nn = @n\n", createFolders = true)
    val generated = TwirlCodegen.compile(
      compilerClasspath,
      TwirlCodegen.collectTemplates(Seq(in), settings.formats),
      dir / "out",
      settings,
      "2.13.18"
    )
    val code = os.read(generated.head)
    assert(code.contains("import _root_.play.twirl.api.TwirlFeatureImports._"), code)
    assert(code.contains("play.twirl.api.TxtFormat"), code)
  }

  tmp.test("a template error names the file, line and column") { dir =>
    val in = dir / "twirl"
    val file = in / "broken.scala.html"
    os.write(file, "@(name: String)\n<p>@if(name) {</p>\n", createFolders = true)
    val error = intercept[TwirlCodegenException] {
      TwirlCodegen.compile(
        compilerClasspath,
        TwirlCodegen.collectTemplates(Seq(in), settings.formats),
        dir / "out",
        settings,
        "3.9.0"
      )
    }
    assert(error.getMessage.startsWith(s"$file:3:1: Expected '}'"), error.getMessage)
  }

  test("a warning when the module has no Twirl or Play dependency") {
    def deps(declarations: String*) = declarations.map(Dependency(_, "3.9.0"))
    assert(
      TwirlTasks.checkTwirlDependency(deps("org.typelevel::cats-core:2.13.0"), "2.0.9").exists(_.contains("twirl-api"))
    )
    assertEquals(TwirlTasks.checkTwirlDependency(deps("org.playframework.twirl::twirl-api:2.0.9"), "2.0.9"), None)
    assertEquals(TwirlTasks.checkTwirlDependency(deps("org.playframework::play:3.0.10"), "2.0.9"), None)
  }
}
