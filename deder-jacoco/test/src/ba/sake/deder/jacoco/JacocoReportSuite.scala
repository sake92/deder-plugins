package ba.sake.deder.jacoco

class JacocoReportSuite extends munit.FunSuite {

  test("includes and excludes match fully qualified class names with * and ?") {
    assert(JacocoReport.isIncluded("a.B", Seq.empty, Seq.empty))
    assert(JacocoReport.isIncluded("a.B", Seq("a.*"), Seq.empty))
    assert(!JacocoReport.isIncluded("b.B", Seq("a.*"), Seq.empty))
    assert(!JacocoReport.isIncluded("a.gen.X", Seq("a.*"), Seq("a.gen.*")))
    assert(JacocoReport.isIncluded("a.B1", Seq("a.B?"), Seq.empty))
    assert(!JacocoReport.isIncluded("a.B12", Seq("a.B?"), Seq.empty))
    assert(JacocoReport.isIncluded("a.B$Inner", Seq("a.B*"), Seq.empty), "$ is not a regex anchor")
  }

  test("class files of a module are filtered by its includes and excludes") {
    val dir = os.temp.dir()
    try {
      Seq("a/B.class", "a/B$C.class", "a/gen/X.class", "a/B.tasty").foreach(f => os.write(dir / os.RelPath(f), "", createFolders = true))
      val module = CoveredModule("m", dir, Seq.empty, Seq.empty, Seq("a.gen.*"))
      assertEquals(JacocoReport.classFiles(module).map(_.relativeTo(dir).toString).sorted, Seq("a/B$C.class", "a/B.class"))
    } finally os.remove.all(dir)
  }

  test("finds different classes with the same name in several modules") {
    val dir = os.temp.dir()
    try {
      def module(id: String, files: (String, String)*) = {
        files.foreach((path, content) => os.write(dir / id / os.RelPath(path), content, createFolders = true))
        CoveredModule(id, dir / id, Seq.empty, Seq.empty, Seq.empty)
      }
      val modules = Seq(
        module("a", "x/Dup.class" -> "1", "x/Same.class" -> "s", "module-info.class" -> "a", "x/A.class" -> "a"),
        module("b", "x/Dup.class" -> "2", "x/Same.class" -> "s", "module-info.class" -> "b")
      )
      val files = modules.flatMap(m => JacocoReport.classFiles(m).map(m -> _))
      assertEquals(JacocoReport.duplicateClasses(files), Seq("x.Dup" -> Seq("a", "b")))
    } finally os.remove.all(dir)
  }

  test("a counter with nothing to cover counts as fully covered") {
    assertEquals(Coverage(0, 0).percent, 100.0)
    assertEquals(Coverage(1, 4).format, "25.00% (1/4)")
  }

  test("summary is formatted, coverage below a minimum is reported") {
    val summary = CoverageSummary(Coverage(3, 4), Coverage(1, 2), Coverage(30, 40), os.root / "p" / "html" / "index.html")
    assertEquals(
      summary.format(os.root / "p"),
      "Line coverage: 75.00% (3/4), branch coverage: 50.00% (1/2), instruction coverage: 75.00% (30/40). Report: html/index.html"
    )
    assertEquals(summary.belowMinimum(0, 0, 0), Seq.empty)
    assertEquals(
      summary.belowMinimum(80, 50, 76),
      Seq("Line coverage 75.00% is below the minimum 80.00%", "Instruction coverage 75.00% is below the minimum 76.00%")
    )
  }

  test("the agent is extracted and attached with an appending destination file") {
    val dir = os.temp.dir()
    try {
      val agent = JacocoAgent.extract(dir)
      assert(os.size(agent) > 0)
      assertEquals(JacocoAgent.jvmOption(agent, dir / "x.exec"), s"-javaagent:$agent=destfile=${dir / "x.exec"},append=true")
    } finally os.remove.all(dir)
  }
}
