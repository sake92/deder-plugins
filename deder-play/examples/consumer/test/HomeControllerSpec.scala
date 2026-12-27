import org.apache.pekko.stream.Materializer
import org.scalatestplus.play.PlaySpec
import org.scalatestplus.play.guice.GuiceOneAppPerSuite
import play.api.test.FakeRequest
import play.api.test.Helpers.*

class HomeControllerSpec extends PlaySpec with GuiceOneAppPerSuite {

  // to read the streamed body of static files
  private implicit lazy val materializer: Materializer = app.materializer

  "the app" should {
    "render the template with reverse routes" in {
      val home = route(app, FakeRequest(controllers.routes.HomeController.index())).get
      status(home) mustBe OK
      contentAsString(home) must include("""href="/hello/world"""")
    }

    "serve static files" in {
      val css = route(app, FakeRequest(GET, "/assets/stylesheets/main.css")).get
      status(css) mustBe OK
      contentAsString(css) must include("darkgreen")
    }
  }
}
