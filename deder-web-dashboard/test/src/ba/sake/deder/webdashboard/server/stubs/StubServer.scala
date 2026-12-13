package ba.sake.deder.webdashboard.server.stubs

import java.time.Duration
import ba.sake.tupson.Json
import ba.sake.deder.webdashboard.dtp.*

/** A [[DederServer]] with canned data, for tests. */
class StubServer(
    val currentRequestsOverride: Option[Seq[LiveRequest]] = None,
    val recentHistory: Seq[CompletedRequest] = Seq.empty,
    totalRequestsServed0: Long = 0L,
    totalErrors0: Long = 0L,
    serverUptime0: Duration = Duration.ZERO,
    val loadedPlugins: Seq[LoadedPluginInfo] = Seq.empty,
    val inMemoryCachesStats: Map[String, InMemCacheStats] = Map.empty,
    val allRequestStatuses: Seq[RequestStatus] = Seq.empty,
    val cancelFn: String => Boolean = _ => false,
    val purgeFn: () => PurgeCachesResult = () => PurgeCachesResult(0, 0, 0),
    val project: ProjectView = ProjectView(java.util.List.of()),
    val allTasks: Seq[TaskInfo] = Seq.empty,
    val runFn: (String, Seq[String]) => Either[String, String] = (_, _) => Left("not supported"),
    val requestFn: String => RequestWire = id => throw IllegalArgumentException(s"unknown request $id"),
    val outputFn: (String, Long) => OutputPage = (_, from) => OutputPage(Seq.empty, from, finished = true, truncated = false)
) extends DederServer {

  def serverInfo: ServerInfo =
    ServerInfo(
      serverVersion = "0.0.0-test",
      projectRoot = "/tmp/project",
      uptimeMillis = serverUptime0.toMillis,
      requestsServed = totalRequestsServed0,
      requestErrors = totalErrors0,
      projectLoaded = true,
      jvm = JvmInfo("21.0.5", "Test Vendor", "TestOS", "x86_64", 8, 512L * 1024 * 1024, 4096L * 1024 * 1024)
    )

  override def currentRequests: Seq[LiveRequest] = currentRequestsOverride.getOrElse(super.currentRequests)
  def cancelRequest(requestId: String): Boolean = cancelFn(requestId)
  def purgeInMemoryCaches(): PurgeCachesResult = purgeFn()
  def runTask(taskName: String, moduleIds: Seq[String]): Either[String, String] = runFn(taskName, moduleIds)
  def request(requestId: String): RequestWire = requestFn(requestId)
  def output(requestId: String, from: Long): OutputPage = outputFn(requestId, from)
}

object StubServer {

  def outputEntry(seq: Long, text: String): Json =
    Json.Obj(
      scala.collection.immutable.VectorMap(
        "seq" -> Json.Num(seq.toString),
        "kind" -> Json.Str("output"),
        "text" -> Json.Str(text)
      )
    )

  def finishedRequest(requestId: String, task: String, success: Boolean, moduleIds: Seq[String]): RequestWire =
    RequestWire(
      requestId = requestId,
      caller = "tooling",
      task = task,
      moduleIds = moduleIds,
      startTime = java.time.Instant.now().toString,
      state = "COMPLETED",
      lockProgress = None,
      stageProgress = None,
      finished = Some(
        RequestFinished(
          durationMillis = 10,
          success = success,
          error = Option.when(!success)("failure"),
          outcomes = Some(moduleIds.map(m => Outcome(m, success, Option.when(!success)("failure"), fromCache = false))),
          summary = None
        )
      )
    )
}
