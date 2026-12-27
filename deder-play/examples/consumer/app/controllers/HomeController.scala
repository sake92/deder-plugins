package controllers

import javax.inject.{Inject, Singleton}
import play.api.mvc.*

@Singleton
class HomeController @Inject() (cc: ControllerComponents, page: views.html.index) extends AbstractController(cc) {

  def index(): Action[AnyContent] = Action { implicit request =>
    Ok(page("Deder"))
  }

  def hello(name: String): Action[AnyContent] = Action {
    Ok(s"Hello $name")
  }
}
