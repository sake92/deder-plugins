package ba.sake.deder.webdashboard.server

import java.time.Instant
import ba.sake.sharaf.*, ba.sake.sharaf.potateh.*
import ba.sake.sharaf.given_ResponseWritable_Html
import ba.sake.deder.*
import ba.sake.deder.config.DederProject
import ba.sake.deder.plugins.WebDashboard.WebDashboardPluginConfig

class DashboardServer(
    config: WebDashboardPluginConfig,
    apiRoutes: ApiRoutes,
    htmlRoutes: HtmlRoutes
) {
  private var server: Option[PotatehSharafServer] = None

  private val routes = Routes.merge(Seq(apiRoutes.routes, htmlRoutes.routes))

  def start(): Unit = {
    server = Some(PotatehSharafServer(routes, config.host, config.port.toInt))
    server.foreach(_.start())
  }

  def stop(): Unit = {
    server.foreach(_.stop())
  }
}
