package ba.sake.deder.packager

import java.io.{BufferedOutputStream, ByteArrayOutputStream, OutputStream}
import java.security.MessageDigest
import scala.util.Using
import org.apache.commons.compress.archivers.ar.{ArArchiveEntry, ArArchiveOutputStream}
import org.apache.commons.compress.archivers.tar.{TarArchiveEntry, TarArchiveOutputStream, TarConstants}
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream

/** Settings of a `.deb` package, resolved for one module. */
final case class DebianSettings(
    packageName: String,
    version: String,
    architecture: String,
    maintainer: String,
    summary: String,
    description: Option[String],
    depends: Seq[String],
    section: String,
    serverApp: Boolean,
    user: String,
    /** The main launcher in `bin/`, run by the service. */
    launcher: String
)

/** Builds `.deb` packages without `dpkg`: an `ar` archive of `debian-binary`, `control.tar.gz` and `data.tar.gz`. */
object Debian {

  /** An entry of `data.tar.gz`, at a path without a leading slash, e.g. `usr/share/app/bin/app`. */
  enum Entry {
    case Dir(path: String)
    case File(path: String, source: os.Path, executable: Boolean)
    case Symlink(path: String, target: String)
    def path: String
  }

  def appDir(name: String) = s"usr/share/$name"
  def confDir(name: String) = s"etc/$name"
  def logDir(name: String) = s"var/log/$name"

  /** A Debian package name: lowercase letters, digits, `+`, `-` and `.`, starting with a letter or digit. */
  def packageName(name: String): String = {
    val lower = name.toLowerCase
    if !lower.matches("[a-z0-9][a-z0-9+.-]+") then
      throw RuntimeException(s"'$name' is not a valid Debian package name: use lowercase letters, digits, +, - and .")
    lower
  }

  /** A Debian version must start with a digit. */
  def checkVersion(version: String): String = {
    if !version.matches("[0-9][A-Za-z0-9.+~:-]*") then
      throw RuntimeException(s"'$version' is not a valid Debian version: it must start with a digit")
    version
  }

  /** The Debian version for a version of the module: pre-releases get a `~`, which dpkg sorts before the release. With
    * the `-` of Maven versions, `1.0.0-SNAPSHOT` would be newer than `1.0.0`.
    */
  def debianVersion(version: String): String =
    checkVersion(PreRelease.replaceAllIn(version, "~$1"))

  private val PreRelease = "(?i)-((?:SNAPSHOT|alpha|beta|milestone|rc|cr|m(?=[.-]?[0-9]))(?![a-z]))".r

  /** Debian architecture of this machine, for a package with a bundled runtime. */
  def hostArchitecture: String = System.getProperty("os.arch") match {
    case "amd64" | "x86_64"  => "amd64"
    case "aarch64" | "arm64" => "arm64"
    case other               => other
  }

  /** Files of the package: the staged directory in `/usr/share/<name>` (its `conf/` in `/etc/<name>`), a `/usr/bin`
    * link to the launcher, and for server applications the systemd unit, `/etc/default/<name>` and the log directory.
    */
  def entries(stagedDir: os.Path, settings: DebianSettings, includeRuntime: Boolean, generated: os.Path): Seq[Entry] = {
    val name = settings.packageName
    val launcherNames = os.list(stagedDir / "bin").map(_.last).filterNot(_.endsWith(".bat")).sorted
    val app = appDir(name)
    val conf = confDir(name)
    def skipped(p: os.Path) = p == stagedDir / "jre" && !includeRuntime
    val staged = os.walk(stagedDir, skip = skipped).sorted.flatMap { p =>
      val rel = p.relativeTo(stagedDir)
      val target = rel.segments.headOption match {
        case Some("conf") => (conf +: rel.segments.drop(1)).mkString("/")
        case _            => (app +: rel.segments).mkString("/")
      }
      if rel.segments == Seq("conf") then None // the directory becomes /etc/<name>
      else if os.isDir(p) then Some(Entry.Dir(target))
      else if rel.segments.last.endsWith(".bat") then None // no use on Debian
      else Some(Entry.File(target, p, Archives.isExecutable(p)))
    }
    val hasConf = os.isDir(stagedDir / "conf")
    val links =
      launcherNames.map(l => Entry.Symlink(s"usr/bin/$l", s"../share/$name/bin/$l")) ++
        Option.when(hasConf || settings.serverApp)(Entry.Symlink(s"$app/conf", s"/$conf"))
    val server =
      if !settings.serverApp then Seq.empty
      else {
        os.write.over(generated / "service", systemdUnit(settings), createFolders = true)
        os.write.over(generated / "default", defaultFile(name), createFolders = true)
        Seq(
          Entry.Dir(logDir(name)),
          Entry.Symlink(s"$app/logs", s"/${logDir(name)}"),
          Entry.File(s"usr/lib/systemd/system/$name.service", generated / "service", executable = false),
          Entry.File(s"etc/default/$name", generated / "default", executable = false)
        )
      }
    val all = staged ++ links ++ server ++ Option.when(settings.serverApp && !hasConf)(Entry.Dir(conf))
    (parentDirs(all) ++ all).distinctBy(_.path)
  }

  /** Directories that contain the entries, so the tar lists every directory before its contents. */
  private def parentDirs(entries: Seq[Entry]): Seq[Entry] =
    entries
      .flatMap(e => e.path.split("/").toSeq.inits.toSeq.drop(1).filter(_.nonEmpty).map(_.mkString("/")))
      .distinct
      .sortBy(_.count(_ == '/'))
      .map(Entry.Dir(_))

  /** Configuration files: dpkg keeps local changes to them on upgrade. */
  def conffiles(entries: Seq[Entry]): Seq[String] =
    entries.collect { case f: Entry.File if f.path.startsWith("etc/") => "/" + f.path }

  def control(settings: DebianSettings, installedSizeKiB: Long): String = {
    val description = settings.description.toSeq
      .flatMap(_.linesIterator.map(line => if line.trim.isEmpty then " ." else s" $line"))
    val fields = Seq(
      "Package" -> settings.packageName,
      "Version" -> settings.version,
      "Section" -> settings.section,
      "Priority" -> "optional",
      "Architecture" -> settings.architecture,
      "Maintainer" -> settings.maintainer,
      "Installed-Size" -> installedSizeKiB.toString
    ) ++ Option.when(settings.depends.nonEmpty)("Depends" -> settings.depends.mkString(", "))
    (fields.map((k, v) => s"$k: $v") :+ s"Description: ${settings.summary}").mkString("\n") +
      description.map("\n" + _).mkString + "\n"
  }

  def systemdUnit(settings: DebianSettings): String = {
    val app = s"/${appDir(settings.packageName)}"
    s"""[Unit]
       |Description=${settings.summary}
       |After=network.target
       |
       |[Service]
       |Type=simple
       |EnvironmentFile=-/etc/default/${settings.packageName}
       |WorkingDirectory=$app
       |ExecStart=$app/bin/${settings.launcher}
       |User=${settings.user}
       |Group=${settings.user}
       |Restart=on-failure
       |RestartSec=5
       |# the JVM exits with 143 on SIGTERM
       |SuccessExitStatus=143
       |
       |[Install]
       |WantedBy=multi-user.target
       |""".stripMargin
  }

  def defaultFile(name: String): String =
    s"""# Environment of the $name service, e.g. JVM options:
       |# JAVA_OPTS="-Xmx512m"
       |""".stripMargin

  /** Maintainer scripts: create the user, enable and start the service, and clean up on purge. They follow what
    * debhelper generates: `deb-systemd-helper` remembers whether the administrator disabled the service, and
    * `deb-systemd-invoke` does not start a disabled one, so upgrades keep it that way.
    * The user stays on purge: it may have existed before the install or be used by other packages (e.g. `www-data`), and
    * files it owns elsewhere would go to the next user that gets its ID.
    * Plain packages need none.
    */
  def scripts(settings: DebianSettings): Seq[(String, String)] =
    if !settings.serverApp then Seq.empty
    else {
      val name = settings.packageName
      val user = settings.user
      val service = s"$name.service"
      val systemd = """[ -d /run/systemd/system ]"""
      Seq(
        "postinst" ->
          s"""#!/bin/sh
             |set -e
             |if [ "$$1" = configure ]; then
             |  getent group $user >/dev/null || groupadd --system $user
             |  getent passwd $user >/dev/null || useradd --system --gid $user --home-dir /${appDir(name)} \\
             |    --no-create-home --shell /usr/sbin/nologin $user
             |  chown -R $user:$user /${logDir(name)}
             |  if deb-systemd-helper --quiet was-enabled $service; then
             |    deb-systemd-helper enable $service >/dev/null || true
             |  else
             |    deb-systemd-helper update-state $service >/dev/null || true
             |  fi
             |  if $systemd; then
             |    systemctl daemon-reload
             |    deb-systemd-invoke restart $service
             |  fi
             |fi
             |""".stripMargin,
        "prerm" ->
          s"""#!/bin/sh
             |set -e
             |if $systemd && [ "$$1" = remove ]; then
             |  systemctl stop $service || true
             |fi
             |""".stripMargin,
        "postrm" ->
          s"""#!/bin/sh
             |set -e
             |if [ "$$1" = remove ] && $systemd; then
             |  systemctl daemon-reload || true
             |fi
             |if [ "$$1" = purge ]; then
             |  if [ -x /usr/bin/deb-systemd-helper ]; then
             |    deb-systemd-helper purge $service >/dev/null || true
             |  fi
             |  rm -rf /${logDir(name)}
             |fi
             |""".stripMargin
      )
    }

  /** Writes the `.deb` file. */
  def write(settings: DebianSettings, entries: Seq[Entry], target: os.Path): os.Path = {
    val files = entries.collect { case f: Entry.File => f }
    val installedSize = (files.map(f => os.size(f.source)).sum + 1023) / 1024
    val md5sums = files.map(f => s"${md5(f.source)}  ${f.path}").mkString("", "\n", "\n")
    val confs = conffiles(entries)
    val controlFiles =
      Seq("control" -> control(settings, installedSize), "md5sums" -> md5sums) ++
        Option.when(confs.nonEmpty)("conffiles" -> confs.mkString("", "\n", "\n"))
    val controlTar = tarGz { out =>
      addDir(out, ".")
      controlFiles.foreach((name, content) => addBytes(out, s"./$name", content.getBytes("UTF-8"), 0x1a4))
      scripts(settings).foreach((name, content) => addBytes(out, s"./$name", content.getBytes("UTF-8"), 0x1ed))
    }
    val dataTar = tarGz { out =>
      addDir(out, ".")
      entries.foreach {
        case Entry.Dir(path) => addDir(out, s"./$path")
        case Entry.File(path, source, executable) =>
          addBytes(out, s"./$path", os.read.bytes(source), if executable then 0x1ed else 0x1a4)
        case Entry.Symlink(path, linkTarget) =>
          val entry = TarArchiveEntry(s"./$path", TarConstants.LF_SYMLINK)
          entry.setLinkName(linkTarget)
          entry.setMode(0x1ff)
          root(entry)
          out.putArchiveEntry(entry)
          out.closeArchiveEntry()
      }
    }
    os.remove(target, checkExists = false)
    Using.resource(ArArchiveOutputStream(BufferedOutputStream(os.write.outputStream(target)))) { ar =>
      def member(name: String, bytes: Array[Byte]): Unit = {
        ar.putArchiveEntry(ArArchiveEntry(name, bytes.length.toLong, 0, 0, 0x81a4, 0L))
        ar.write(bytes)
        ar.closeArchiveEntry()
      }
      member("debian-binary", "2.0\n".getBytes("UTF-8"))
      member("control.tar.gz", controlTar)
      member("data.tar.gz", dataTar)
    }
    target
  }

  private def md5(file: os.Path): String =
    MessageDigest.getInstance("MD5").digest(os.read.bytes(file)).map(b => f"$b%02x").mkString

  private def tarGz(write: TarArchiveOutputStream => Unit): Array[Byte] = {
    val bytes = ByteArrayOutputStream()
    Using.resource(TarArchiveOutputStream(GzipCompressorOutputStream(bytes: OutputStream))) { out =>
      out.setLongFileMode(TarArchiveOutputStream.LONGFILE_GNU)
      write(out)
      out.finish()
    }
    bytes.toByteArray
  }

  /** Owned by root, with a fixed time, so the same inputs give the same package. */
  private def root(entry: TarArchiveEntry): Unit = {
    entry.setUserId(0)
    entry.setGroupId(0)
    entry.setUserName("root")
    entry.setGroupName("root")
    entry.setModTime(0L)
  }

  private def addDir(out: TarArchiveOutputStream, path: String): Unit = {
    val entry = TarArchiveEntry(if path.endsWith("/") then path else s"$path/")
    entry.setMode(0x1ed)
    root(entry)
    out.putArchiveEntry(entry)
    out.closeArchiveEntry()
  }

  private def addBytes(out: TarArchiveOutputStream, path: String, bytes: Array[Byte], mode: Int): Unit = {
    val entry = TarArchiveEntry(path)
    entry.setSize(bytes.length.toLong)
    entry.setMode(mode)
    root(entry)
    out.putArchiveEntry(entry)
    out.write(bytes)
    out.closeArchiveEntry()
  }
}
