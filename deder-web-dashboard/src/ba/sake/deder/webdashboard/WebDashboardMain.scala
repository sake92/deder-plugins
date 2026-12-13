package ba.sake.deder.webdashboard

import java.nio.file.Path
import ba.sake.deder.tooling.client.DederToolingClient
import ba.sake.deder.webdashboard.dtp.SocketDederServer
import ba.sake.deder.webdashboard.server.*

/** Settings of the web dashboard, from its command line flags. */
case class DashboardConfig(
    host: String = "127.0.0.1",
    port: Int = 9292,
    statsRefreshIntervalMs: Int = 1000,
    tasksMaxConcurrent: Int = 3,
    tasksMaxHistory: Int = 200,
    socket: String = ".deder/server-tooling.sock"
)

object DashboardConfig {
  def parse(args: Seq[String]): DashboardConfig = {
    def flag(name: String): Option[String] =
      val idx = args.indexOf(name)
      Option.when(idx >= 0 && idx + 1 < args.length)(args(idx + 1))
    val defaults = DashboardConfig()
    DashboardConfig(
      host = flag("--host").getOrElse(defaults.host),
      port = flag("--port").map(_.toInt).getOrElse(defaults.port),
      statsRefreshIntervalMs = flag("--refresh-ms").map(_.toInt).getOrElse(defaults.statsRefreshIntervalMs),
      tasksMaxConcurrent = flag("--tasks-max-concurrent").map(_.toInt).getOrElse(defaults.tasksMaxConcurrent),
      tasksMaxHistory = flag("--tasks-max-history").map(_.toInt).getOrElse(defaults.tasksMaxHistory),
      socket = flag("--socket").getOrElse(defaults.socket)
    )
  }
}

/** `deder tool web`: serves the web dashboard, reading the Deder server over the Deder Tooling Protocol. It runs in the
  * project root, where the server listens on `.deder/server-tooling.sock`.
  */
@main def WebDashboardMain(args: String*): Unit = {
  val config = DashboardConfig.parse(args)
  val server = SocketDederServer(DederToolingClient(Path.of(config.socket)))
  val projectRoot = server.serverInfo.projectRoot
  val dashboardService = DashboardService(server)
  val executionLog = TaskExecutionLog(config.tasksMaxHistory)
  val taskRunner = TaskRunner(server, executionLog, config.tasksMaxConcurrent)
  val apiRoutes = ApiRoutes(dashboardService, server, executionLog, taskRunner, projectRoot)
  val htmlRoutes = HtmlRoutes(config, dashboardService, server, executionLog, taskRunner, projectRoot)
  val dashboard = DashboardServer(config, apiRoutes, htmlRoutes)
  println(s"Deder web dashboard: http://${config.host}:${config.port}")
  dashboard.start()
}
