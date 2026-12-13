package ba.sake.deder.webdashboard

class DashboardConfigSuite extends munit.FunSuite {

  test("defaults") {
    val config = DashboardConfig.parse(Seq.empty)
    assertEquals(config.port, 9292)
    assertEquals(config.socket, ".deder/server-tooling.sock")
  }

  test("flags override defaults") {
    val config = DashboardConfig.parse(Seq("--port", "8080", "--host", "0.0.0.0", "--socket", "/tmp/x.sock"))
    assertEquals(config.port, 8080)
    assertEquals(config.host, "0.0.0.0")
    assertEquals(config.socket, "/tmp/x.sock")
  }
}
