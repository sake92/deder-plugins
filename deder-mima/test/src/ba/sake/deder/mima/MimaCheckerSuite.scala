package ba.sake.deder.mima

import ba.sake.deder.plugins.Mima
import javax.tools.ToolProvider

class MimaCheckerSuite extends munit.FunSuite {

  private val v1 = """package lib;
    |public class Api {
    |  public int kept() { return 1; }
    |  public int removed() { return 2; }
    |}
    |""".stripMargin

  private val v2 = """package lib;
    |public class Api {
    |  public int kept() { return 1; }
    |  public int added() { return 3; }
    |}
    |""".stripMargin

  private def compile(source: String): os.Path = {
    val dir = os.temp.dir(prefix = "mima-test")
    val src = dir / "src" / "lib" / "Api.java"
    os.write(src, source, createFolders = true)
    val out = dir / "classes"
    os.makeDir.all(out)
    val exit = ToolProvider.getSystemJavaCompiler.run(null, null, null, "-d", out.toString, src.toString)
    assertEquals(exit, 0)
    out
  }

  private lazy val previousDir = compile(v1)
  private lazy val currentDir = compile(v2)

  private def config(
      direction: Mima.CheckDirection = Mima.CheckDirection.BACKWARD,
      binary: Seq[ProblemFilterSpec] = Seq.empty,
      backward: Map[String, Seq[ProblemFilterSpec]] = Map.empty
  ) = ResolvedMimaConfig(
    enabled = true,
    previousVersions = Seq("1.0.0"),
    previousArtifacts = Seq.empty,
    checkDirection = direction,
    binaryIssueFilters = binary,
    backwardIssueFilters = backward,
    forwardIssueFilters = Map.empty,
    excludeAnnotations = Seq.empty,
    reportSignatureProblems = false
  )

  private def run(cfg: ResolvedMimaConfig, prevVersion: String = "1.0.0"): ArtifactReport =
    MimaChecker
      .check(Seq.empty, currentDir, Seq(PreviousArtifact(s"lib:$prevVersion", prevVersion, previousDir)), cfg)
      .head

  test("backward check reports a removed method with a filter suggestion") {
    val report = run(config())
    assertEquals(report.problems.size, 1, report.problems)
    val problem = report.problems.head
    assertEquals(problem.direction, "backward")
    assert(problem.description.contains("removed"), problem.description)
    assertEquals(
      problem.filterSuggestion,
      """new ProblemFilter { problem = "DirectMissingMethodProblem"; name = "lib.Api.removed" }"""
    )
  }

  test("forward check reports the added method too") {
    val report = run(config(direction = Mima.CheckDirection.BOTH))
    assertEquals(report.problems.map(_.direction).sorted, Seq("backward", "forward"))
    assert(report.problems.exists(_.description.contains("added")), report.problems)
  }

  test("binary filters exclude matching problems and are counted") {
    val report = run(config(binary = Seq(ProblemFilterSpec("DirectMissingMethodProblem", "lib.Api.*"))))
    assertEquals(report.problems, Seq.empty)
    assertEquals(report.filteredCount, 1)
  }

  test("'Problem' matches every problem type") {
    val report = run(config(direction = Mima.CheckDirection.BOTH, binary = Seq(ProblemFilterSpec("Problem", "lib.*"))))
    assertEquals(report.problems, Seq.empty)
    assertEquals(report.filteredCount, 2)
  }

  test("versioned filters apply to previous versions up to and including the key") {
    val filters = Map("1.0.0" -> Seq(ProblemFilterSpec("DirectMissingMethodProblem", "lib.Api.removed")))
    assertEquals(run(config(backward = filters), prevVersion = "0.9.0").problems, Seq.empty)
    assertEquals(run(config(backward = filters), prevVersion = "1.0.0").problems, Seq.empty)
    assertEquals(run(config(backward = filters), prevVersion = "1.1.0").problems.size, 1)
  }

  test("unknown problem types are rejected") {
    val error = intercept[IllegalArgumentException](
      MimaChecker.toMimaFilter(ProblemFilterSpec("NoSuchProblem", "lib.*"))
    )
    assert(error.getMessage.contains("NoSuchProblem"), error.getMessage)
    intercept[IllegalArgumentException](MimaChecker.toMimaFilter(ProblemFilterSpec("ProblemFilters", "lib.*")))
  }
}
