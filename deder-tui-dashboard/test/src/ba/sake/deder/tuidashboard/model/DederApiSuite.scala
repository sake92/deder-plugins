package ba.sake.deder.tuidashboard.model

import ba.sake.tupson.{*, given}

class DederApiSuite extends munit.FunSuite {

  private def format(entry: String) = DederApi.formatEntry(entry.parseJson[Json])

  test("output entries become readable log lines") {
    assertEquals(format("""{"seq":0,"kind":"output","text":"done"}"""), Some("done"))
    assertEquals(
      format("""{"seq":1,"kind":"log","level":"INFO","moduleId":"app","message":"Compiling 3 files"}"""),
      Some("[INFO] [app] Compiling 3 files")
    )
    assertEquals(
      format("""{"seq":2,"kind":"compileDiagnostic","moduleId":"app","severity":"ERROR","path":"A.scala","line":3,"column":5,"message":"Not found: x"}"""),
      Some("[ERROR] [app] A.scala:3:5 Not found: x")
    )
  }

  test("unknown and noisy entry kinds are skipped") {
    assertEquals(format("""{"seq":3,"kind":"taskProgress","moduleId":"app","task":"compile","progress":1,"total":2}"""), None)
    assertEquals(format("""{"seq":4,"kind":"somethingNew"}"""), None)
  }

  test("protocol results decode with unknown fields and nulls") {
    val json = """{"requestId":"r1","caller":"cli","task":"compile","moduleIds":["a"],"startTime":"2027-01-10T10:00:00Z",
      "state":"COMPLETED","lockProgress":null,"stageProgress":null,"newField":1,
      "finished":{"durationMillis":5,"success":true,"error":null,"outcomes":null,"summary":"ok"}}"""
    val req = json.parseJson[DederApi.Request]
    assertEquals(req.finished.map(_.summary), Some(Some("ok")))
    assertEquals(req.lockProgress, None)
  }
}
