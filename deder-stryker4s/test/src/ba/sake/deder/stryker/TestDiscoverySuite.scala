package ba.sake.deder.stryker

import stryker4s.log.{Level, Logger}
import stryker4s.testrunner.api

class TestDiscoverySuite extends munit.FunSuite {

  test("finds the framework and fingerprint of each test class, warns about the others") {
    var warnings = Seq.empty[String]
    given Logger = new Logger {
      def log(level: Level, msg: => String): Unit = if level == Level.Warn then warnings :+= msg
      def log(level: Level, msg: => String, t: => Throwable): Unit = log(level, msg)
    }
    val suite = classOf[TestDiscoverySuite].getName
    val groups = TestDiscovery.discover(
      Seq("org.example.Missing", "munit.Framework"),
      Seq(suite, "java.lang.String"),
      sys.props("java.class.path").split(java.io.File.pathSeparator).toSeq
    )
    assertEquals(groups.map(_.frameworkClass), Seq("munit.Framework"))
    assertEquals(groups.flatMap(_.taskDefs).map(_.fullyQualifiedName), Seq(suite))
    groups.head.taskDefs.head.fingerprint match {
      case f: api.SubclassFingerprint => assertEquals((f.isModule, f.superclassName), (false, "munit.Suite"))
      case other                      => fail(s"Unexpected fingerprint: $other")
    }
    assertEquals(warnings, Seq("Stryker4s cannot run these tests: java.lang.String"))
  }
}
