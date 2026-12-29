//> using scala 3.9.0
//> using dep com.lihaoyi::mainargs:0.7.8
//> using dep com.lihaoyi::os-lib:0.11.10

// End-to-end check of the plugins with cached tasks: build, change an input, build, change the plugin config, build.
// Unit tests cannot see a task that misses one of its inputs and returns an old result from the cache.
//
// It publishes the plugins locally, then runs one small project per plugin, all at the same time:
//
//   scala-cli scripts/e2e.scala
//   scala-cli scripts/e2e.scala -- protobuf pkl

import java.util.concurrent.{Callable, Executors}
import java.util.jar.JarFile
import scala.jdk.CollectionConverters.*
import scala.util.{Failure, Success, Try, Using}
import mainargs.{Leftover, ParserForMethods, arg, main}

val root = os.Path(os.proc("git", "rev-parse", "--show-toplevel").call().out.trim())

def abort(message: String): Nothing = {
  Console.err.println(s"error: $message")
  sys.exit(1)
}

class CheckFailed(message: String) extends Exception(message)

def fail(message: String): Nothing = throw CheckFailed(message)

/** Runs Deder and returns its exit code. The output goes to a file: a server that Deder starts could keep a pipe open.
  */
def deder(cwd: os.Path, log: os.Path, args: Seq[String]): Int =
  os.proc("deder", args).call(cwd = cwd, stdin = "", stdout = log, mergeErrIntoOut = true, check = false).exitCode

/** A project that uses one plugin, in its own directory. */
class Project(plugin: String, version: String, val dir: os.Path) {

  private val log = dir / "build.log"

  def output: String = if os.exists(log) then os.read(log) else ""

  def out(module: String, task: String): os.Path = dir / ".deder/out" / module / task

  def write(file: os.SubPath, content: String): Unit = os.write.over(dir / file, content, createFolders = true)

  def append(file: os.SubPath, content: String): Unit = os.write.append(dir / file, content)

  /** @param modules
    *   the content of deder.pkl's `modules`
    * @param config
    *   the plugin's config for all modules
    * @param extra
    *   other top-level definitions of deder.pkl
    */
  def configure(modules: String, config: String = "", extra: String = ""): Unit = {
    write(
      "PklProject",
      s"""amends "pkl:Project"
         |dependencies {
         |  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.28.0" }
         |  ["$plugin"] = import("$root/deder-$plugin/pkl/PklProject")
         |}
         |""".stripMargin
    )
    // e.g. SpringBootPlugin, in SpringBootPlugin.pkl
    val pluginClass = plugin.split('-').map(_.capitalize).mkString + "Plugin"
    write(
      "deder.pkl",
      s"""amends "@deder/DederProject.pkl"
         |import "@$plugin/$pluginClass.pkl" as P
         |plugins { new P.$pluginClass { version = "$version"; config { defaults { $config } } } }
         |modules { $modules }
         |$extra
         |""".stripMargin
    )
  }

  def build(args: String*): Unit =
    if deder(dir, log, Seq("exec", "--no-color") ++ args) != 0 then fail(s"deder exec ${args.mkString(" ")}")

  def checkFails(args: String*): Unit =
    if deder(dir, log, Seq("exec", "--no-color") ++ args) == 0 then fail(s"did not fail: deder exec ${args.mkString(" ")}")

  /** The same build again must not run the task with this output directory. */
  def checkCached(taskOut: os.Path, args: String*): Unit = {
    val metadata = taskOut / "metadata.json"
    if !os.exists(metadata) then fail(s"no $metadata")
    val before = os.mtime(metadata)
    build(args*)
    if os.mtime(metadata) != before then fail(s"not cached: deder exec ${args.mkString(" ")}")
  }
}

/** Whether a file, or any file in a directory, has the text. */
def contains(path: os.Path, text: String): Boolean = {
  if !os.exists(path) then fail(s"no $path")
  // Latin-1 can decode binary files too
  os.walk(path, includeTarget = true).filter(os.isFile).exists(os.read(_, "ISO-8859-1").contains(text))
}

def checkHas(path: os.Path, text: String): Unit =
  if !contains(path, text) then fail(s"expected '$text' in $path")

def checkHasNot(path: os.Path, text: String): Unit =
  if contains(path, text) then fail(s"unexpected '$text' in $path")

def checkEquals(what: String, actual: String, expected: String): Unit =
  if actual != expected then fail(s"$what is '$actual', expected '$expected'")

// ---- one check per plugin

val JavaModule = """new JavaModule { id = "m"; root = "." }"""
val ScalaModule = """new ScalaModule { id = "m"; root = "."; scalaVersion = "3.9.0" }"""

def checkAvro(p: Project): Unit = {
  val out = p.out("m", "avroGenerate")
  def schema(field: String) =
    s"""{"type":"record","name":"A","namespace":"x","fields":[{"name":"$field","type":{"type":"array","items":"int"}}]}"""
  p.write("avro/A.avsc", schema("one"))
  p.configure(ScalaModule)
  p.build("-t", "avroGenerate")
  checkHas(out / "sources", "one: Seq[Int]")
  p.checkCached(out, "-t", "avroGenerate")

  p.write("avro/A.avsc", schema("two"))
  p.build("-t", "avroGenerate")
  checkHas(out / "sources", "two: Seq[Int]")

  p.configure(ScalaModule, """types { arrayType = "ScalaVector" }""")
  p.build("-t", "avroGenerate")
  checkHas(out / "sources", "two: Vector[Int]")
}

def checkJapicmp(p: Project): Unit = {
  val reports = p.out("lib", "japicmpCompare") / "reports"
  // publishLocal writes to the local Maven repository, so the old version comes from another library
  val modules =
    """new JavaModule {
      |  id = "lib"; root = "lib"; publish = true
      |  pomSettings { groupId = "org.slf4j"; artifactId = "slf4j-api"; version = "2.0.17" }
      |}
      |new JavaModule { id = "app"; root = "app" }""".stripMargin
  p.write("lib/src/A.java", "package x; public class A { public void one() {} }\n")
  p.write("app/src/B.java", "package y; public class B {}\n")
  p.configure(modules)
  // nothing to compare without an old version
  p.build("-t", "japicmp")
  if os.exists(reports) then fail("compared without an old version")

  p.build("-t", "japicmp", "-m", "lib", "--", "--old-version", "2.0.16", "--new-version", "2.0.17")
  checkHas(reports / "japicmp.diff", "slf4j-api-2.0.17.jar against slf4j-api-2.0.16.jar")

  p.configure(modules, """oldVersion = "2.0.16"; includes { "x" }""")
  p.build("-t", "japicmpReport", "-m", "lib")
  checkHas(reports / "japicmp.diff", "NEW CLASS: PUBLIC(+) x.A")
  checkHas(p.out("lib", "japicmpReport") / "api-report.html", "x.A")

  p.write("lib/src/A.java", "package x; public class A { public void two() {} }\n")
  p.build("-t", "japicmp", "-m", "lib")
  checkHas(reports / "japicmp.diff", "two()")

  // the module has none of the classes of the old version
  p.configure(modules, """oldVersion = "2.0.16"; failOnBinaryIncompatibility = true""")
  p.checkFails("-t", "japicmp", "-m", "lib")
  checkHas(p.dir / "build.log", "Forbidden API changes")
}

def checkJavaFormat(p: Project): Unit = {
  val out = p.out("m", "javaFormatCheck")
  p.write("src/A.java", "class A {\n  int a;\n}\n")
  p.configure(JavaModule)
  p.build("-t", "javaFormatCheck")
  p.checkCached(out, "-t", "javaFormatCheck")

  p.write("src/A.java", "class A{int b;}\n")
  p.checkFails("-t", "javaFormatCheck")
  p.build("-t", "javaFormat")
  checkEquals("A.java", os.read(p.dir / "src/A.java"), "class A {\n  int b;\n}\n")
  p.build("-t", "javaFormatCheck")

  p.configure(JavaModule, """style = "palantir"""")
  p.checkFails("-t", "javaFormatCheck")
  p.build("-t", "javaFormat")
  checkEquals("A.java", os.read(p.dir / "src/A.java"), "class A {\n    int b;\n}\n")
  p.build("-t", "javaFormatCheck")
}

def checkPkl(p: Project): Unit = {
  val out = p.out("m", "pklJavaCodegen")
  def config(extra: String) = s"""enabled = true; javaCodegen { sourceModules { "conf/*.pkl" }; $extra }"""
  p.write("conf/App.pkl", "module x.App\none: String\n")
  p.configure(JavaModule, config(""))
  p.build("-t", "pklJavaCodegen")
  checkHas(out / "sources", "String one")
  checkHasNot(out / "sources", "getOne()")
  p.checkCached(out, "-t", "pklJavaCodegen")

  p.append("conf/App.pkl", "two: String\n")
  p.build("-t", "pklJavaCodegen")
  checkHas(out / "sources", "String two")

  p.configure(JavaModule, config("generateGetters = true"))
  p.build("-t", "pklJavaCodegen")
  checkHas(out / "sources", "getOne()")
}

def checkPlay(p: Project): Unit = {
  val out = p.out("m", "playRoutes")
  val modules =
    """new ScalaModule {
      |  id = "m"; root = "."; scalaVersion = "3.9.0"; sources = new { "app" }; resources = new { "conf" }
      |}""".stripMargin
  os.makeDir(p.dir / "app")
  p.write("conf/routes", "GET /one controllers.Home.one()\n")
  p.configure(modules)
  p.build("-t", "playRoutes")
  checkHas(out / "sources", "controllers.Home.one")
  p.checkCached(out, "-t", "playRoutes")

  p.append("conf/routes", "GET /two controllers.Home.two()\n")
  p.build("-t", "playRoutes")
  checkHas(out / "sources", "controllers.Home.two")
  checkHas(out / "sources", "class ReverseHome")

  p.configure(modules, "reverseRouter = false; jsReverseRouter = false")
  p.build("-t", "playRoutes")
  checkHasNot(out / "sources", "class ReverseHome")
}

def checkProtobuf(p: Project): Unit = {
  val out = p.out("m", "protobufGenerate")
  val descriptor = p.out("m", "protobufGenerateResources") / "resources/app.desc"
  val protoc = """protoc { kind = "binary-maven"; dependency = "com.google.protobuf:protoc:4.36.2" }"""
  p.write("protobuf/app.proto", "syntax = \"proto3\";\npackage x;\nmessage One { string a = 1; }\n")
  p.configure(JavaModule, s"""$protoc; descriptor { fileName = "app.desc" }""")
  p.build("-t", "protobufGenerateResources")
  checkHas(descriptor, "One")
  p.checkCached(out, "-t", "protobufGenerateResources")

  // nothing but the descriptor is generated, so the generated sources stay the same
  p.append("protobuf/app.proto", "message Two { string b = 1; }\n")
  p.build("-t", "protobufGenerateResources")
  checkHas(descriptor, "Two")

  p.configure(JavaModule, s"""$protoc; builtins { new { name = "java" } }""")
  p.build("-t", "protobufGenerateResources")
  checkHas(out / "sources", "class App")
  if os.exists(descriptor) then fail("the descriptor is still in the resources")
}

def checkScoverage(p: Project): Unit = {
  val core = """local const c = new ScalaModule { id = "c"; root = "c"; scalaVersion = "3.9.0" }"""
  val modules =
    """c
      |new ScalaTestModule {
      |  id = "t"; root = "t"; scalaVersion = "3.9.0"; moduleDeps { c }; deps { "org.scalameta::munit:1.3.7" }
      |}""".stripMargin
  def coverage(): String = {
    p.build("-t", "scoverageReport", "-m", "t")
    """Statement coverage: \S+ \([\d/]+\)""".r.findFirstIn(p.output).getOrElse(fail("no statement coverage"))
  }
  p.write("c/src/A.scala", "package a\nobject A { def f(x: Int) = if x > 0 then 1 else 2 }\n")
  p.write("c/src/B.scala", "package b\nobject B { def g = 3 }\n")
  p.write("t/src/T.scala", "class T extends munit.FunSuite { test(\"f\") { assertEquals(a.A.f(1), 1) } }\n")
  p.configure(modules, extra = core)
  val everything = coverage()
  // the second build compiles once more, as an input's hash still changes after the first one; then it is cached
  coverage()
  p.checkCached(p.out("c", "scoverageCompile"), "-t", "scoverageReport", "-m", "t")

  p.configure(modules, """excludedPackages { "b.*" }""", extra = core)
  val withoutB = coverage()
  if withoutB == everything then fail(s"excludedPackages did not change the coverage: $everything")

  p.append("c/src/A.scala", "object A2 { def h = 4 }\n")
  if coverage() == withoutB then fail(s"a new class did not change the coverage: $withoutB")
}

def checkSourcegen(p: Project): Unit = {
  val out = p.out("m", "sourcegenGenerate")
  // copies its config into a generated source
  def script(name: String, value: Int): Unit = p.write(
    os.sub / "deder/sourcegen" / s"$name.scala",
    s"""@main def gen$name(configPath: String): Unit =
       |  val config = java.nio.file.Path.of(configPath)
       |  val text = java.nio.file.Files.readString(config).replaceAll("[^a-z0-9-]+", " ")
       |  val source = s"// $$text\\nobject $name { val v = $value }\\n"
       |  java.nio.file.Files.writeString(config.getParent.resolve("sources/$name.scala"), source)
       |""".stripMargin
  )
  script("One", 1)
  script("Two", 2)
  p.configure(ScalaModule)
  p.build("-t", "compile")
  checkHas(out / "sources/Two.scala", "val v = 2")
  p.checkCached(out, "-t", "compile")

  script("One", 11)
  p.build("-t", "compile")
  checkHas(out / "sources/One.scala", "val v = 11")

  os.remove(p.dir / "deder/sourcegen/Two.scala")
  p.build("-t", "compile")
  if os.exists(out / "sources/Two.scala") then fail("the source of a deleted script is still there")

  p.configure(ScalaModule, """extra { ["key"] = "changed-value" }""")
  p.build("-t", "compile")
  checkHas(out / "sources/One.scala", "changed-value")
}

def checkSpringBoot(p: Project): Unit = {
  val out = p.out("m", "springBootJar")
  def inJar[T](f: JarFile => T): T = Using.resource(JarFile((out / "m-spring-boot.jar").toIO))(f)
  def startClass(): String = inJar(_.getManifest.getMainAttributes.getValue("Start-Class"))
  for name <- Seq("One", "Two") do
    p.write(
      os.sub / "src/x" / s"$name.java",
      s"package x; public class $name { public static void main(String[] args) {} }\n"
    )
  p.configure(JavaModule, """mainClass = "x.One"""")
  p.build("-t", "springBootJar")
  checkEquals("Start-Class", startClass(), "x.One")
  p.checkCached(out, "-t", "springBootJar")

  p.write("src/x/Three.java", "package x; class Three {}\n")
  p.build("-t", "springBootJar")
  if !inJar(_.entries.asScala.exists(_.getName.endsWith("x/Three.class"))) then fail("a new class is not in the jar")

  p.configure(JavaModule, """mainClass = "x.Two"""")
  p.build("-t", "springBootJar")
  checkEquals("Start-Class", startClass(), "x.Two")
}

val checks: Seq[(String, Project => Unit)] = Seq(
  "avro" -> checkAvro,
  "japicmp" -> checkJapicmp,
  "java-format" -> checkJavaFormat,
  "pkl" -> checkPkl,
  "play" -> checkPlay,
  "protobuf" -> checkProtobuf,
  "scoverage" -> checkScoverage,
  "sourcegen" -> checkSourcegen,
  "spring-boot" -> checkSpringBoot
)

// ---- run them

/** Publishes the plugins to the local Maven repository, and returns their version. */
def publishLocally(plugins: Seq[String], log: os.Path): String = {
  def exec(args: String*): String = {
    val exitCode = deder(root, log, Seq("exec", "--no-color") ++ args)
    if exitCode != 0 then abort(s"deder exec ${args.mkString(" ")}\n${os.read(log)}")
    os.read(log)
  }
  exec(Seq("-t", "publishLocal") ++ plugins.flatMap(plugin => Seq("-m", s"deder-$plugin"))*)
  val output = exec("-t", "version", "-m", s"deder-${plugins.head}")
  """(?m)^\s+(\d+\.\d+\.\d+(?:-SNAPSHOT)?)$""".r
    .findFirstMatchIn(output)
    .map(_.group(1))
    .getOrElse(abort(s"could not read the version of the plugins:\n$output"))
}

/** Runs the check, prints its result and returns whether it passed. */
def runCheck(project: Project, name: String, check: Project => Unit): Boolean =
  Try(check(project)) match {
    case Success(_) =>
      println(s"OK      $name")
      true
    case Failure(e) =>
      val reason = e match {
        case failed: CheckFailed => failed.getMessage
        case other               => (other.toString +: other.getStackTrace.toSeq).mkString("\n")
      }
      val details = reason.linesIterator ++ project.output.linesIterator.toSeq.takeRight(40)
      // one println, as the checks run at the same time
      println((s"FAILED  $name" +: details.map("        " + _).toSeq).mkString("\n"))
      false
  }

object E2e {

  def main(args: Array[String]): Unit = ParserForMethods(this).runOrExit(args.toSeq)

  @main(doc = "Check that the plugins' cached tasks see changed inputs and config")
  def run(
      @arg(doc = "The plugins to check, e.g. protobuf. Without any, all that have a check")
      plugins: Leftover[String]
  ): Unit = {
    val names = checks.map(_._1)
    val unknown = plugins.value.diff(names)
    if unknown.nonEmpty then abort(s"no check for ${unknown.mkString(", ")}, only for ${names.mkString(", ")}")
    val selected = checks.filter((name, _) => plugins.value.isEmpty || plugins.value.contains(name))

    val work = os.temp.dir(prefix = "deder-plugins-e2e-", deleteOnExit = false)
    // a hook, so that Ctrl+C also stops the projects' Deder servers
    sys.addShutdownHook {
      os.list(work).filter(os.isDir).foreach(dir => Try(deder(dir, work / "shutdown.log", Seq("shutdown"))))
      os.remove.all(work)
    }

    println(s"Publishing locally: ${selected.map(_._1).mkString(", ")}")
    val version = publishLocally(selected.map(_._1), work / "publish.log")
    val tasks = selected.map { (name, check) =>
      val dir = work / name
      os.makeDir(dir)
      (() => runCheck(Project(name, version, dir), name, check)): Callable[Boolean]
    }
    val passed = Using.resource(Executors.newFixedThreadPool(tasks.size)) { executor =>
      executor.invokeAll(tasks.asJava).asScala.toSeq.map(_.get())
    }
    if passed.contains(false) then sys.exit(1)
  }
}
