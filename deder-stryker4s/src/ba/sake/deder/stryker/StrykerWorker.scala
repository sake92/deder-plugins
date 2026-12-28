package ba.sake.deder.stryker

import cats.effect.{Deferred, ExitCode, IO, IOApp}
import java.io.File
import scala.concurrent.duration.FiniteDuration
import stryker4s.log.{Level, Logger}
import stryker4s.run.threshold.ErrorStatus

/** Runs Stryker4s in its own JVM, with stryker4s-core on the classpath. It must use only the JDK, the Scala library and
  * [[StrykerTasks.workerDependencies]]: the plugin API and os-lib are not on its classpath.
  *
  * Arguments: the job file ([[StrykerJob]]), then Stryker4s' command line arguments. It prints [[WorkerOutput]] lines.
  * An `IOApp`, so that terminating it stops the test JVMs too.
  */
object StrykerWorker extends IOApp {

  def run(args: List[String]): IO[ExitCode] = {
    given log: Logger = WorkerLogger
    val program = for {
      job <- IO.blocking(StrykerJob.read(File(args.head)))
      // shared by the test JVMs, set after the first test run
      timeout <- Deferred[IO, FiniteDuration]
      status <- StrykerRun(job, File(args.head), args.tail, timeout).run
    } yield if status == ErrorStatus then ExitCode(WorkerOutput.BelowBreakExitCode) else ExitCode.Success
    program.handleErrorWith { e =>
      IO {
        log.debug("Stryker4s failed", e)
        val message = Option(e.getMessage).filter(_.nonEmpty).getOrElse(e.toString)
        log.error(message)
        println(WorkerOutput.format(WorkerOutput.Result, message.linesIterator.next()))
      }.as(ExitCode.Error)
    }
  }
}

private object WorkerLogger extends Logger {

  // Deder shows the log level in color itself
  override protected lazy val colorEnabled: Boolean = false

  def log(level: Level, msg: => String): Unit = {
    val kind = level match {
      case Level.Debug => WorkerOutput.Debug
      case Level.Info  => WorkerOutput.Info
      case Level.Warn  => WorkerOutput.Warn
      case Level.Error => WorkerOutput.Error
    }
    println(WorkerOutput.format(kind, msg))
  }

  def log(level: Level, msg: => String, e: => Throwable): Unit = {
    log(level, msg)
    val trace = java.io.StringWriter()
    e.printStackTrace(java.io.PrintWriter(trace, true))
    log(Level.Debug, trace.toString)
  }
}
