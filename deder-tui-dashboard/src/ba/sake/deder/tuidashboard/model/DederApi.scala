package ba.sake.deder.tuidashboard.model

import java.io.{BufferedReader, InputStreamReader}
import java.net.{StandardProtocolFamily, UnixDomainSocketAddress}
import java.nio.channels.{Channels, SocketChannel}
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import scala.collection.immutable.VectorMap
import scala.jdk.CollectionConverters.*
import scala.util.Using
import ba.sake.tupson.{*, given}

/** Client of the Deder Tooling Protocol (JSON-RPC 2.0 over `.deder/server-tooling.sock`), see
  * https://sake92.github.io/deder/reference/tooling-protocol.html
  *
  * Turns protocol results into the dashboard's view models.
  */
final class DederApi(socketPath: Path) {
  import DederApi.*

  private val ids = AtomicLong()

  /** One connection per call: cheap on a Unix socket, and no shared connection state to manage. */
  def call[R: JsonRW](method: String, params: Json = Json.Obj(VectorMap.empty)): R = {
    val id = ids.incrementAndGet()
    val request =
      Json.Obj(
        VectorMap(
          "jsonrpc" -> Json.Str("2.0"),
          "id" -> Json.Num(id.toString),
          "method" -> Json.Str(method),
          "params" -> params
        )
      )
    val line = Using.resource(SocketChannel.open(StandardProtocolFamily.UNIX)) { channel =>
      channel.connect(UnixDomainSocketAddress.of(socketPath))
      val out = Channels.newOutputStream(channel)
      out.write(((request: Json).toJson() + "\n").getBytes(StandardCharsets.UTF_8))
      out.flush()
      channel.shutdownOutput()
      val reader = new BufferedReader(new InputStreamReader(Channels.newInputStream(channel), StandardCharsets.UTF_8))
      Option(reader.readLine()).getOrElse(throw ApiException(s"$method: no response from the Deder server"))
    }
    line.parseJson[Json] match {
      case Json.Obj(fields) =>
        fields.get("error") match {
          case Some(err) => throw ApiException(s"$method: ${err.toJson()}")
          case None      => fields.getOrElse("result", Json.Null).toJson().parseJson[R]
        }
      case other => throw ApiException(s"$method: unexpected response ${other.toJson()}")
    }
  }

  private def obj(fields: (String, Json)*): Json = Json.Obj(VectorMap.from(fields))

  // ---- view models ----

  def modules(): Seq[ApiModule] =
    call[Seq[Module]]("modules/list").map(m => ApiModule(m.id, m.`type`, m.moduleDeps.size))

  def taskNames(): Seq[String] =
    call[Seq[TaskInfo]]("tasks/list").map(_.name).distinct.sorted

  def overview(): StatsOverview = {
    val info = call[ServerInfo]("server/info")
    StatsOverview(info.requestsServed, info.requestErrors, info.uptimeMillis / 1000)
  }

  def currentRequests(): Seq[ApiRequestStatus] =
    call[Seq[Request]]("requests/list").map { r =>
      ApiRequestStatus(
        requestId = r.requestId,
        caller = r.caller.toUpperCase,
        taskName = r.task,
        moduleIds = r.moduleIds,
        startTimeMs = millis(r.startTime),
        state = r.state match {
          case "QUEUED"          => ApiRequestState.Queued
          case "ACQUIRING_LOCKS" => ApiRequestState.AcquiringLocks
          case "EXECUTING"       => ApiRequestState.Executing
          case _                 => ApiRequestState.Unknown
        },
        lockProgress = r.lockProgress.map(l => ApiLockProgress(l.acquired, l.total, l.blockingOn, l.heldBy)),
        taskProgress = r.stageProgress.map(s =>
          ApiTaskStageProgress(
            s.currentStage,
            s.totalStages,
            s.completed.size,
            s.failed.size,
            s.skipped.size,
            s.running.size,
            s.pending.size
          )
        )
      )
    }

  def history(): Seq[ApiHistoryEntry] =
    historyRequests().map { r =>
      ApiHistoryEntry(
        requestId = r.requestId,
        caller = r.caller.toUpperCase,
        taskName = r.task,
        moduleIds = r.moduleIds,
        startTimeMs = millis(r.startTime),
        durationMs = r.finished.map(_.durationMillis).getOrElse(0L),
        success = r.finished.exists(_.success)
      )
    }

  /** Aggregates per task, computed from the recent history. */
  def taskAggregates(): Seq[ApiTaskAggregate] =
    historyRequests().groupBy(_.task).toSeq.map { (task, requests) =>
      val durations = requests.map(_.finished.map(_.durationMillis).getOrElse(0L))
      val longest = requests.maxBy(_.finished.map(_.durationMillis).getOrElse(0L))
      ApiTaskAggregate(
        taskName = task,
        invocations = requests.size.toLong,
        errors = requests.count(!_.finished.exists(_.success)).toLong,
        totalTimeMs = durations.sum,
        avgTimeMs = if durations.isEmpty then 0 else durations.sum / durations.size,
        minTimeMs = if durations.isEmpty then 0 else durations.min,
        maxTimeMs = if durations.isEmpty then 0 else durations.max,
        longestModuleId = longest.moduleIds.headOption.getOrElse("")
      )
    }

  /** Failed requests per task and modules, computed from the recent history. */
  def errorSummary(): Seq[ApiErrorSummaryEntry] =
    historyRequests()
      .filterNot(_.finished.exists(_.success))
      .groupBy(r => (r.task, r.moduleIds.sorted))
      .toSeq
      .map { case ((task, moduleIds), failures) => ApiErrorSummaryEntry(task, moduleIds, failures.size.toLong) }
      .sortBy(-_.errorCount)

  def serverInfo(): ApiServerInfo = {
    val info = call[ServerInfo]("server/info")
    val plugins = call[Seq[Plugin]]("plugins/list")
    val moduleCount = if info.projectLoaded then call[Seq[Module]]("modules/list").size else 0
    val mb = 1024L * 1024L
    ApiServerInfo(
      dederVersion = info.serverVersion,
      jdkVersion = info.jvm.javaVersion,
      jdkVendor = info.jvm.javaVendor,
      osName = info.jvm.osName,
      osArch = info.jvm.osArch,
      processors = info.jvm.processors,
      maxHeapMB = info.jvm.heapMaxBytes / mb,
      usedHeapMB = info.jvm.heapUsedBytes / mb,
      uptimeSecs = info.uptimeMillis / 1000,
      moduleCount = moduleCount,
      pluginCount = plugins.size,
      projectRoot = info.projectRoot,
      plugins = plugins.map(p => ApiPluginInfo(p.id, p.tasks.size, p.tasks))
    )
  }

  private def historyRequests(): Seq[Request] =
    call[Seq[Request]]("requests/history")

  // ---- runs started from the dashboard ----

  private final case class StartedRun(requestId: String, task: String, moduleIds: Seq[String], startTimeMs: Long)
  private final class RunOutput {
    val text = new StringBuilder
    var next = 0L
  }

  private val startedRuns = new java.util.concurrent.ConcurrentLinkedDeque[StartedRun]()
  private val runOutputs = new ConcurrentHashMap[String, RunOutput]()

  /** Starts a task, returns its request id. */
  def runTask(task: String, moduleIds: Seq[String]): String = {
    val params = obj("task" -> Json.Str(task), "moduleIds" -> Json.Arr(moduleIds.map(Json.Str(_)).toVector))
    val requestId = call[RunResult]("tasks/run", params).requestId
    startedRuns.addFirst(StartedRun(requestId, task, moduleIds, System.currentTimeMillis()))
    requestId
  }

  def cancel(requestId: String): Boolean =
    call[CancelResult]("requests/cancel", obj("requestId" -> Json.Str(requestId))).cancelled

  /** The runs started from this dashboard, newest first, with their output so far. */
  def runs(): Seq[ApiExecEntry] =
    startedRuns.asScala.toSeq.map { run =>
      val req = call[Request]("requests/get", obj("requestId" -> Json.Str(run.requestId)))
      val output = runOutputs.computeIfAbsent(run.requestId, _ => new RunOutput)
      output.synchronized {
        val page = call[OutputPage](
          "requests/output",
          obj("requestId" -> Json.Str(run.requestId), "from" -> Json.Num(output.next.toString))
        )
        page.entries.flatMap(formatEntry).foreach(line => output.text.append(line).append('\n'))
        output.next = page.next
      }
      val status = req.finished match {
        case Some(f) if f.success => "SUCCESS"
        case Some(f) if f.error.exists(_.contains("cancelled")) => "CANCELLED"
        case Some(_)              => "FAILURE"
        case None                 => if req.state == "QUEUED" then "PENDING" else "RUNNING"
      }
      ApiExecEntry(
        execId = run.requestId,
        taskName = run.task,
        moduleIds = run.moduleIds,
        startTimeMs = run.startTimeMs,
        endTimeMs = req.finished.map(f => millis(req.startTime) + f.durationMillis),
        status = status,
        output = output.synchronized(output.text.toString),
        error = req.finished.flatMap(_.error),
        requestId = Some(run.requestId),
        renderedSummary = req.finished.flatMap(_.summary)
      )
    }
}

object DederApi {

  final class ApiException(message: String) extends RuntimeException(message)

  // Protocol types: only the fields the dashboard uses, tupson ignores the rest.
  case class Jvm(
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
      jvm: Jvm
  ) derives JsonRW
  case class Module(id: String, `type`: String, moduleDeps: Seq[String]) derives JsonRW
  case class TaskInfo(name: String) derives JsonRW
  case class Lock(acquired: Int, total: Int, blockingOn: Option[String], heldBy: Option[String]) derives JsonRW
  case class Stage(
      currentStage: Int,
      totalStages: Int,
      completed: Seq[String],
      failed: Seq[String],
      skipped: Seq[String],
      running: Seq[String],
      pending: Seq[String]
  ) derives JsonRW
  case class Finished(durationMillis: Long, success: Boolean, error: Option[String], summary: Option[String])
      derives JsonRW
  case class Request(
      requestId: String,
      caller: String,
      task: String,
      moduleIds: Seq[String],
      startTime: String,
      state: String,
      lockProgress: Option[Lock],
      stageProgress: Option[Stage],
      finished: Option[Finished]
  ) derives JsonRW
  case class OutputPage(entries: Seq[Json], next: Long, finished: Boolean) derives JsonRW
  case class Plugin(id: String, tasks: Seq[String]) derives JsonRW
  case class RunResult(requestId: String) derives JsonRW
  case class CancelResult(cancelled: Boolean) derives JsonRW

  private def millis(isoTime: String): Long =
    try Instant.parse(isoTime).toEpochMilli
    catch { case _: Exception => 0L }

  /** A readable line for an output entry, e.g. `[INFO] [app] Compiling 3 files`. Unknown kinds are skipped. */
  def formatEntry(entry: Json): Option[String] = entry match {
    case Json.Obj(fields) =>
      def s(name: String): Option[String] = fields.get(name).collect { case Json.Str(v) => v }
      def n(name: String): Option[String] = fields.get(name).collect { case Json.Num(v) => v }
      val module = s("moduleId").map(m => s"[$m] ").getOrElse("")
      s("kind") match {
        case Some("output") => s("text")
        case Some("log")    => Some(s"[${s("level").getOrElse("INFO")}] $module${s("message").getOrElse("")}")
        case Some("compileDiagnostic") =>
          val location = Seq(s("path"), n("line"), n("column")).flatten.mkString(":")
          Some(s"[${s("severity").getOrElse("ERROR")}] $module$location ${s("message").getOrElse("")}")
        case Some("compileFinished") =>
          Some(s"[INFO] ${module}compiled: ${n("errors").getOrElse("0")} errors, ${n("warnings").getOrElse("0")} warnings")
        case Some("runSubprocess") => Some("[WARN] The task wants to run a process; run it from a terminal with `deder exec`")
        case _                     => None
      }
    case _ => None
  }
}
