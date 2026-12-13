package ba.sake.deder.webdashboard.dtp

import java.io.{BufferedReader, InputStreamReader}
import java.net.{StandardProtocolFamily, UnixDomainSocketAddress}
import java.nio.channels.{Channels, SocketChannel}
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.time.{Duration, Instant}
import java.util.concurrent.atomic.AtomicLong
import scala.collection.immutable.VectorMap
import scala.jdk.CollectionConverters.*
import scala.util.Using
import ba.sake.tupson.{*, given}

/* The dashboard's view of the Deder server, read over the Deder Tooling Protocol (JSON-RPC 2.0 over
 * `.deder/server-tooling.sock`), see https://sake92.github.io/deder/reference/tooling-protocol.html
 */

enum RequestState:
  case QUEUED, ACQUIRING_LOCKS, EXECUTING, COMPLETED

enum LogLevel:
  case ERROR, WARNING, INFO, DEBUG, TRACE

case class LockProgress(acquired: Int, total: Int, blockingOn: Option[String], heldBy: Option[String]) derives JsonRW

case class TaskStageProgress(
    currentStage: Int,
    totalStages: Int,
    completed: Seq[String],
    failed: Seq[String],
    skipped: Seq[String],
    running: Seq[String],
    pending: Seq[String]
) derives JsonRW

case class LiveRequest(requestId: String, caller: String, taskName: String, moduleIds: Seq[String], startTime: Instant)

case class CompletedRequest(
    requestId: String,
    caller: String,
    taskName: String,
    moduleIds: Seq[String],
    startTime: Instant,
    duration: Duration,
    success: Boolean,
    error: Option[String]
)

case class RequestStatus(
    requestId: String,
    caller: String,
    taskName: String,
    moduleIds: Seq[String],
    startTime: Instant,
    state: RequestState,
    lockProgress: Option[LockProgress],
    taskProgress: Option[TaskStageProgress]
)

case class LoadedPluginInfo(id: String, taskNames: Seq[String], error: Option[String] = None)

case class InMemCacheStats(hitCount: Long, missCount: Long, hitRate: Double, estimatedSize: Long, evictionCount: Long)

case class PurgeCachesResult(cachesCleared: Int, bspEntriesRemoved: Int, historyEntriesRemoved: Int)

case class TaskInfo(name: String, description: String, category: String, singleton: Boolean, internal: Boolean = false)

/** A module; `typeName` is e.g. `SCALA`, `SCALA_JS_TEST`, `JAVA`. */
final class ModuleInfo(
    val id: String,
    val typeName: String,
    val scalaVersion: Option[String],
    val scalaJsVersion: Option[String],
    val scalaNativeVersion: Option[String]
) {
  var moduleDeps: java.util.List[ModuleInfo] = java.util.List.of()
}

final case class ProjectView(modules: java.util.List[ModuleInfo])

case class JvmInfo(
    javaVersion: String,
    javaVendor: String,
    osName: String,
    osArch: String,
    processors: Int,
    heapUsedBytes: Long,
    heapMaxBytes: Long
) derives JsonRW

case class ServerInfo(
    serverVersion: String,
    projectRoot: String,
    uptimeMillis: Long,
    requestsServed: Long,
    requestErrors: Long,
    projectLoaded: Boolean,
    jvm: JvmInfo
) derives JsonRW

/** One run or request, as returned by `requests/get`. */
case class RequestFinished(
    durationMillis: Long,
    success: Boolean,
    error: Option[String],
    outcomes: Option[Seq[Outcome]],
    summary: Option[String]
) derives JsonRW
case class Outcome(moduleId: String, success: Boolean, error: Option[String], fromCache: Boolean) derives JsonRW
case class RequestWire(
    requestId: String,
    caller: String,
    task: String,
    moduleIds: Seq[String],
    startTime: String,
    state: String,
    lockProgress: Option[LockProgress],
    stageProgress: Option[TaskStageProgress],
    finished: Option[RequestFinished]
) derives JsonRW
case class OutputPage(entries: Seq[Json], next: Long, finished: Boolean, truncated: Boolean) derives JsonRW

final class DederApiException(val code: Int, message: String) extends RuntimeException(message)

/** JSON-RPC client: one connection per call, cheap on a Unix socket. */
final class DederApi(socketPath: Path) {
  private val ids = AtomicLong()

  def call[R: JsonRW](method: String, params: (String, Json)*): R = {
    val request = Json.Obj(
      VectorMap(
        "jsonrpc" -> Json.Str("2.0"),
        "id" -> Json.Num(ids.incrementAndGet().toString),
        "method" -> Json.Str(method),
        "params" -> Json.Obj(VectorMap.from(params))
      )
    )
    val line = Using.resource(SocketChannel.open(StandardProtocolFamily.UNIX)) { channel =>
      channel.connect(UnixDomainSocketAddress.of(socketPath))
      val out = Channels.newOutputStream(channel)
      out.write(((request: Json).toJson() + "\n").getBytes(StandardCharsets.UTF_8))
      out.flush()
      channel.shutdownOutput()
      val reader = new BufferedReader(new InputStreamReader(Channels.newInputStream(channel), StandardCharsets.UTF_8))
      Option(reader.readLine()).getOrElse(throw DederApiException(0, s"$method: no response from the Deder server"))
    }
    line.parseJson[Json] match {
      case Json.Obj(fields) =>
        fields.get("error") match {
          case Some(Json.Obj(err)) =>
            val code = err.get("code").collect { case Json.Num(n) => n.toInt }.getOrElse(0)
            val msg = err.get("message").collect { case Json.Str(m) => m }.getOrElse(err.toString)
            throw DederApiException(code, msg)
          case Some(other) => throw DederApiException(0, s"$method: ${other.toJson()}")
          case None        => fields.getOrElse("result", Json.Null).toJson().parseJson[R]
        }
      case other => throw DederApiException(0, s"$method: unexpected response ${other.toJson()}")
    }
  }
}

/** The data the dashboard pages show. [[SocketDederServer]] reads it from the Deder server; tests stub it. */
trait DederServer {
  def serverInfo: ServerInfo
  def serverUptime: Duration = Duration.ofMillis(serverInfo.uptimeMillis)
  def totalRequestsServed: Long = serverInfo.requestsServed
  def totalErrors: Long = serverInfo.requestErrors
  def allRequestStatuses: Seq[RequestStatus]
  def currentRequests: Seq[LiveRequest] =
    allRequestStatuses.map(r => LiveRequest(r.requestId, r.caller, r.taskName, r.moduleIds, r.startTime))
  def recentHistory: Seq[CompletedRequest]
  def loadedPlugins: Seq[LoadedPluginInfo]
  def inMemoryCachesStats: Map[String, InMemCacheStats]
  def cancelRequest(requestId: String): Boolean
  def purgeInMemoryCaches(): PurgeCachesResult
  def project: ProjectView
  def allTasks: Seq[TaskInfo]

  /** Starts a task, returns its request id, or the reason it could not start (e.g. unknown task). */
  def runTask(taskName: String, moduleIds: Seq[String]): Either[String, String]
  def request(requestId: String): RequestWire
  def output(requestId: String, from: Long): OutputPage
}

/** Reads everything over the Deder Tooling Protocol. */
final class SocketDederServer(api: DederApi) extends DederServer {
  import DederServer.*

  private def str(s: String): Json = Json.Str(s)

  private def toInstant(iso: String): Instant =
    try Instant.parse(iso)
    catch { case _: Exception => Instant.EPOCH }

  def serverInfo: ServerInfo = api.call[ServerInfo]("server/info")

  def allRequestStatuses: Seq[RequestStatus] =
    api.call[Seq[RequestWire]]("requests/list").map { r =>
      RequestStatus(
        r.requestId,
        r.caller,
        r.task,
        r.moduleIds,
        toInstant(r.startTime),
        parseState(r.state),
        r.lockProgress,
        r.stageProgress
      )
    }

  def recentHistory: Seq[CompletedRequest] =
    api.call[Seq[RequestWire]]("requests/history").map { r =>
      val f = r.finished
      CompletedRequest(
        r.requestId,
        r.caller,
        r.task,
        r.moduleIds,
        toInstant(r.startTime),
        Duration.ofMillis(f.map(_.durationMillis).getOrElse(0L)),
        f.exists(_.success),
        f.flatMap(_.error)
      )
    }

  def loadedPlugins: Seq[LoadedPluginInfo] =
    api.call[Seq[PluginWire]]("plugins/list").map(p => LoadedPluginInfo(p.id, p.tasks, p.error))

  def inMemoryCachesStats: Map[String, InMemCacheStats] =
    api
      .call[Seq[CacheWire]]("caches/list")
      .map(c => c.name -> InMemCacheStats(c.hits, c.misses, c.hitRate, c.estimatedSize, c.evictions))
      .toMap

  def cancelRequest(requestId: String): Boolean =
    api.call[CancelWire]("requests/cancel", "requestId" -> str(requestId)).cancelled

  def purgeInMemoryCaches(): PurgeCachesResult = {
    val res = api.call[PurgeWire]("caches/purge")
    PurgeCachesResult(res.cachesCleared, bspEntriesRemoved = 0, res.historyEntriesRemoved)
  }

  def project: ProjectView = {
    val wires = api.call[Seq[ModuleWire]]("modules/list")
    val modules = wires.map { m =>
      m.id -> ModuleInfo(
        m.id,
        m.`type`.toUpperCase.replace('-', '_'),
        m.scalaVersion,
        m.scalaJsVersion,
        m.scalaNativeVersion
      )
    }.toMap
    wires.foreach(w => modules(w.id).moduleDeps = w.moduleDeps.flatMap(modules.get).asJava)
    ProjectView(wires.map(w => modules(w.id)).asJava)
  }

  def allTasks: Seq[TaskInfo] =
    api.call[Seq[TaskWire]]("tasks/list").map(t => TaskInfo(t.name, t.description, t.category, t.singleton))

  def runTask(taskName: String, moduleIds: Seq[String]): Either[String, String] =
    try {
      Right(
        api
          .call[RunWire](
            "tasks/run",
            "task" -> str(taskName),
            "moduleIds" -> Json.Arr(moduleIds.map(str).toVector)
          )
          .requestId
      )
    } catch { case e: DederApiException => Left(e.getMessage) }

  def request(requestId: String): RequestWire =
    api.call[RequestWire]("requests/get", "requestId" -> str(requestId))

  def output(requestId: String, from: Long): OutputPage =
    api.call[OutputPage]("requests/output", "requestId" -> str(requestId), "from" -> Json.Num(from.toString))
}

object DederServer {
  case class PluginWire(id: String, tasks: Seq[String], error: Option[String]) derives JsonRW
  case class CacheWire(name: String, estimatedSize: Long, hits: Long, misses: Long, hitRate: Double, evictions: Long)
      derives JsonRW
  case class CancelWire(cancelled: Boolean) derives JsonRW
  case class PurgeWire(cachesCleared: Int, historyEntriesRemoved: Int) derives JsonRW
  case class ModuleWire(
      id: String,
      `type`: String,
      moduleDeps: Seq[String],
      scalaVersion: Option[String],
      scalaJsVersion: Option[String],
      scalaNativeVersion: Option[String]
  ) derives JsonRW
  case class TaskWire(name: String, description: String, category: String, singleton: Boolean) derives JsonRW
  case class RunWire(requestId: String) derives JsonRW

  def parseState(state: String): RequestState =
    RequestState.values.find(_.toString == state).getOrElse(RequestState.QUEUED)

  /** A readable line for an output entry, e.g. `[INFO] [app] Compiling 3 files`, if it is shown at `logLevel`. */
  def formatEntry(entry: Json, logLevel: LogLevel): Option[String] = entry match {
    case Json.Obj(fields) =>
      def s(name: String): Option[String] = fields.get(name).collect { case Json.Str(v) => v }
      def n(name: String): Option[String] = fields.get(name).collect { case Json.Num(v) => v }
      val module = s("moduleId").map(m => s"[$m] ").getOrElse("")
      s("kind") match {
        case Some("output") => s("text")
        case Some("log") =>
          val level = s("level").flatMap(l => LogLevel.values.find(_.toString == l)).getOrElse(LogLevel.INFO)
          Option.when(level.ordinal <= logLevel.ordinal)(s"[$level] $module${s("message").getOrElse("")}")
        case Some("compileDiagnostic") =>
          val location = Seq(s("path"), n("line"), n("column")).flatten.mkString(":")
          Some(s"[${s("severity").getOrElse("ERROR")}] $module$location ${s("message").getOrElse("")}")
        case _ => None
      }
    case _ => None
  }

  def isRunSubprocess(entry: Json): Boolean = entry match {
    case Json.Obj(fields) => fields.get("kind").contains(Json.Str("runSubprocess"))
    case _                => false
  }
}
