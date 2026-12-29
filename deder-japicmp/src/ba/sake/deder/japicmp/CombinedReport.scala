package ba.sake.deder.japicmp

import ba.sake.tupson.JsonRW
import ba.sake.deder.plugin.given

/** The reports of one compared module, in `dir`. */
private[japicmp] final case class ModuleReport(
    moduleId: String,
    oldLabel: String,
    newLabel: String,
    semver: String,
    incompatibility: Option[String],
    dir: os.Path
) derives JsonRW {

  def summary: String = {
    val suggestion = semver match {
      case "1.0.0" => "major version change (incompatible changes)"
      case "0.1.0" => "minor version change"
      case "0.0.1" => "patch version change"
      case other   => s"version change of $other"
    }
    s"$newLabel vs $oldLabel: japicmp suggests a $suggestion"
  }
}

/** One HTML and one text file with the reports of many modules. */
private[japicmp] object CombinedReport {

  val HtmlFile = "api-report.html"
  val TextFile = "api-report.diff"

  def write(reports: Seq[ModuleReport], out: os.Path): Unit = {
    os.write.over(out / HtmlFile, html(reports))
    os.write.over(out / TextFile, text(reports))
  }

  private def text(reports: Seq[ModuleReport]): String =
    reports
      .map { report =>
        val line = "=" * 50
        s"$line\n ${report.moduleId}: ${report.summary}\n$line\n${os.read(report.dir / JapicmpRun.TextReport).trim}\n"
      }
      .mkString("\n")

  /** Every page of japicmp has its own scripts and the same element ids, so each one stays a document of its own, in a
    * frame. The file does not need any other.
    */
  private def html(reports: Seq[ModuleReport]): String = {
    val links = reports.map { r =>
      s"""<li><a href="#${escape(r.moduleId)}">${escape(r.moduleId)}</a>: ${escape(r.summary)}</li>"""
    }
    val sections = reports.map { r =>
      val page = escape(os.read(r.dir / JapicmpRun.HtmlReport))
      s"""<section id="${escape(r.moduleId)}">
         |<h2>${escape(r.moduleId)}</h2>
         |<iframe title="${escape(r.moduleId)}" srcdoc="$page"></iframe>
         |</section>""".stripMargin
    }
    s"""<!DOCTYPE html>
       |<html lang="en">
       |<head>
       |<meta charset="UTF-8">
       |<meta name="viewport" content="width=device-width, initial-scale=1">
       |<title>API changes</title>
       |<style>
       |:root { color-scheme: light dark; }
       |body { font-family: system-ui, sans-serif; margin: 1.5rem; }
       |iframe { width: 100%; height: 85vh; border: 1px solid #8888; }
       |</style>
       |</head>
       |<body>
       |<h1>API changes</h1>
       |<ul>
       |${links.mkString("\n")}
       |</ul>
       |${sections.mkString("\n")}
       |</body>
       |</html>
       |""".stripMargin
  }

  private def escape(text: String): String =
    text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
