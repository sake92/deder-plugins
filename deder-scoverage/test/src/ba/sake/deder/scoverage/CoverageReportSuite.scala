package ba.sake.deder.scoverage

class CoverageReportSuite extends munit.FunSuite {

  private val summary = CoverageSummary(75.0, 3, 4, 50.0, 1, 2, os.root / "p" / "out" / "html" / "index.html")

  test("summary is formatted with counts and the report path relative to the project") {
    assertEquals(
      summary.format(os.root / "p"),
      "Statement coverage: 75.00% (3/4), branch coverage: 50.00% (1/2). Report: out/html/index.html"
    )
  }

  test("coverage below a minimum is reported, a minimum of 0 never fails") {
    assertEquals(summary.belowMinimum(0, 0), Seq.empty)
    assertEquals(summary.belowMinimum(75, 50), Seq.empty)
    assertEquals(
      summary.belowMinimum(80, 60),
      Seq(
        "Statement coverage 75.00% is below the minimum 80.00%",
        "Branch coverage 50.00% is below the minimum 60.00%"
      )
    )
  }

  test("cleaning measurements keeps the statement metadata") {
    val dir = os.temp.dir()
    try {
      os.write(dir / CoverageReport.CoverageFileName, "meta")
      os.write(dir / "scoverage.measurements.1", "1")
      os.write(dir / "scoverage.measurements.main-2", "2")
      CoverageReport.cleanMeasurements(dir)
      assertEquals(os.list(dir).map(_.last), Seq(CoverageReport.CoverageFileName))
    } finally os.remove.all(dir)
  }
}
