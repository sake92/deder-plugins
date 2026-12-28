package ba.sake.deder.stryker

import java.io.IOException
import java.util.concurrent.{LinkedBlockingQueue, TimeUnit}
import ba.sake.deder.plugin.Logger

/** Runs [[StrykerWorker]] and answers its compile requests. */
private[stryker] object WorkerProcess {

  /** @param compile
    *   compiles the mutated sources. Called on this thread, because `TaskContext.compile` needs the task's thread.
    * @return
    *   the worker's result
    */
  def run(command: Seq[String], cwd: os.Path, env: Map[String, String], log: Logger)(
      compile: () => Seq[CompileError]
  ): String = {
    val lines = LinkedBlockingQueue[String]()
    var result = ""
    val worker = os
      .proc(command)
      .spawn(
        cwd = cwd,
        env = env,
        stdin = os.Pipe,
        stdout = os.ProcessOutput.Readlines(lines.put),
        mergeErrIntoOut = true
      )

    def handle(line: String): Unit = WorkerOutput.parse(line) match {
      case (WorkerOutput.Compile, _)   => answer(CompileErrors.render(compile()))
      case (WorkerOutput.Result, text) => result = text
      case (WorkerOutput.Error, text)  => log.error(text)
      case (WorkerOutput.Warn, text)   => log.warn(text)
      case (WorkerOutput.Info, text)   => log.info(text)
      case (_, text)                   => log.debug(text)
    }
    def answer(text: String): Unit =
      try {
        worker.stdin.write(s"$text\n".getBytes("UTF-8"))
        worker.stdin.flush()
      } catch {
        // the worker has ended: its exit code tells why
        case e: IOException => log.debug(s"Could not answer the Stryker4s process: $e")
      }

    try {
      while worker.isAlive() do Option(lines.poll(100, TimeUnit.MILLISECONDS)).foreach(handle)
      // also waits for the rest of the output
      worker.join()
      while !lines.isEmpty do handle(lines.take())
    } finally if worker.isAlive() then {
      // Cancelled, or compiling crashed. The worker may wait for an answer, which this ends.
      try worker.stdin.close()
      catch case _: IOException => ()
      // It stops its test JVMs when it is terminated, so it gets some time
      worker.destroy(shutdownGracePeriod = 10000)
    }
    worker.exitCode() match {
      case 0                               => result
      case WorkerOutput.BelowBreakExitCode => throw RuntimeException(result)
      case code =>
        val reason = if result.isEmpty then s"exit code $code" else result
        throw RuntimeException(s"Stryker4s failed: $reason")
    }
  }
}
