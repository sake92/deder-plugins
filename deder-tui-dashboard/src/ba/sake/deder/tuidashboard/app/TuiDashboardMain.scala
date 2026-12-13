package ba.sake.deder.tuidashboard.app

import layoutz.Key
import ba.sake.deder.tuidashboard.model.DederApi

@main def TuiDashboardMain(args: String*): Unit = {
  // `deder tool tui` runs in the project root, where the server listens on .deder/server-tooling.sock
  val socket = parseFlagValue(args.toSeq, "--socket", ".deder/server-tooling.sock")
  val pollMs = parseFlagValue(args.toSeq, "--poll-ms", "1000").toInt

  // Safety net: if the JVM is killed by an external signal (e.g. Ctrl+C / SIGINT)
  // before the app can run its normal cleanup, restore the terminal to a sane state
  // so the user's shell does not hang or appear frozen.
  Runtime.getRuntime.addShutdownHook(Thread(() => {
    System.out.print("\u001b[?25h") // show cursor (if hidden)
    System.out.print("\u001b[0m")  // reset all SGR attributes
    System.out.flush()
  }))

  DashboardApp(DederApi(java.nio.file.Path.of(socket)), socket, pollMs).run(
    tickIntervalMs = 100,
    renderIntervalMs = 50,
    clearOnStart = true,
    clearOnExit = true,
    quitKey = Key.Ctrl('c')
  )
}

def parseFlagValue(args: Seq[String], flag: String, default: String): String = {
  val idx = args.indexOf(flag)
  if idx >= 0 && idx + 1 < args.length then args(idx + 1) else default
}
