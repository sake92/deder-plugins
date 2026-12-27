package ba.sake.deder.packager

import scala.util.Using
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream
import org.apache.commons.compress.archivers.tar.{TarArchiveEntry, TarArchiveInputStream}
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream

class DebianSuite extends munit.FunSuite {

  private val settings = DebianSettings("greeter", "1.0.0", "all", "Jane <jane@example.com>", "Greets people",
    Some("Greets everyone.\n\nPolitely."), Seq("java17-runtime-headless"), "java", serverApp = false, user = "greeter", launcher = "greeter")

  private def withStaged(test: (os.Path, os.Path) => Unit): Unit = {
    val tmp = os.temp.dir()
    try {
      val dir = tmp / "stage"
      os.write(dir / "bin" / "greeter", "#!/bin/sh", createFolders = true, perms = "rwxr-xr-x")
      os.write(dir / "bin" / "greeter.bat", "@echo off")
      os.write(dir / "bin" / "migrate", "#!/bin/sh", perms = "rwxr-xr-x")
      os.write(dir / "lib" / "app.jar", "jar", createFolders = true)
      os.write(dir / "conf" / "application.ini", "-J-Xmx1g", createFolders = true)
      os.write(dir / "jre" / "bin" / "java", "", createFolders = true)
      test(dir, tmp)
    } finally os.remove.all(tmp)
  }

  private def paths(entries: Seq[Debian.Entry]) = entries.map {
    case Debian.Entry.Dir(p)        => s"$p/"
    case f: Debian.Entry.File       => f.path
    case Debian.Entry.Symlink(p, t) => s"$p -> $t"
  }

  test("package names and versions are checked") {
    assertEquals(Debian.packageName("Greeter"), "greeter")
    intercept[RuntimeException](Debian.packageName("my_app"))
    assertEquals(Debian.checkVersion("1.0.0-SNAPSHOT"), "1.0.0-SNAPSHOT")
    intercept[RuntimeException](Debian.checkVersion("v1.0"))
  }

  test("a plain package: the app in /usr/share, conf in /etc, a /usr/bin link, no .bat, no runtime") {
    withStaged { (dir, tmp) =>
      val entries = paths(Debian.entries(dir, settings, includeRuntime = false, tmp / "gen"))
      assertEquals(
        entries.filterNot(_.endsWith("/")).sorted,
        Seq(
          "etc/greeter/application.ini",
          "usr/bin/greeter -> ../share/greeter/bin/greeter",
          "usr/bin/migrate -> ../share/greeter/bin/migrate",
          "usr/share/greeter/bin/greeter",
          "usr/share/greeter/bin/migrate",
          "usr/share/greeter/conf -> /etc/greeter",
          "usr/share/greeter/lib/app.jar"
        )
      )
      assert(entries.indexOf("usr/") < entries.indexOf("usr/share/"), entries)
      assertEquals(Debian.conffiles(Debian.entries(dir, settings, false, tmp / "gen")), Seq("/etc/greeter/application.ini"))
    }
  }

  test("the bundled runtime is included when asked") {
    withStaged { (dir, tmp) =>
      assert(paths(Debian.entries(dir, settings, includeRuntime = true, tmp / "gen")).contains("usr/share/greeter/jre/bin/java"))
    }
  }

  test("a server application adds the systemd unit, /etc/default and the log directory") {
    withStaged { (dir, tmp) =>
      val server = settings.copy(serverApp = true)
      val entries = Debian.entries(dir, server, includeRuntime = false, tmp / "gen")
      val all = paths(entries)
      assert(all.contains("usr/lib/systemd/system/greeter.service"), all)
      assert(all.contains("etc/default/greeter"), all)
      assert(all.contains("var/log/greeter/"), all)
      assert(all.contains("usr/share/greeter/logs -> /var/log/greeter"), all)
      assertEquals(Debian.conffiles(entries).sorted, Seq("/etc/default/greeter", "/etc/greeter/application.ini"))
      val unit = Debian.systemdUnit(server)
      assert(unit.contains("ExecStart=/usr/share/greeter/bin/greeter"), unit)
      assert(unit.contains("User=greeter"), unit)
      assert(unit.contains("EnvironmentFile=-/etc/default/greeter"), unit)
      assertEquals(Debian.scripts(server).map(_._1), Seq("postinst", "prerm", "postrm"))
      // the user may have existed before the install, or be shared with other packages
      Debian.scripts(server).foreach((name, script) => assert(!script.contains("userdel"), name))
      Debian.scripts(server).foreach((name, script) => assert(!script.contains("groupdel"), name))
      assertEquals(Debian.scripts(settings), Seq.empty)
    }
  }

  test("pre-release versions sort before the release") {
    Seq(
      "1.0.0" -> "1.0.0",
      "1.0.0-SNAPSHOT" -> "1.0.0~SNAPSHOT",
      "1.0.0-RC1" -> "1.0.0~RC1",
      "1.0.0-M2-SNAPSHOT" -> "1.0.0~M2~SNAPSHOT",
      "1.0.0-beta.1" -> "1.0.0~beta.1",
      "1.0.0-3" -> "1.0.0-3",
      "1.0.0-main-SNAPSHOT" -> "1.0.0-main~SNAPSHOT",
      "1.0.0-alphabet" -> "1.0.0-alphabet"
    ).foreach((version, expected) => assertEquals(Debian.debianVersion(version), expected))
    intercept[RuntimeException](Debian.debianVersion("v1"))
  }

  test("the control file has the fields and a folded description") {
    assertEquals(
      Debian.control(settings, 42),
      """Package: greeter
        |Version: 1.0.0
        |Section: java
        |Priority: optional
        |Architecture: all
        |Maintainer: Jane <jane@example.com>
        |Installed-Size: 42
        |Depends: java17-runtime-headless
        |Description: Greets people
        | Greets everyone.
        | .
        | Politely.
        |""".stripMargin
    )
  }

  test("the .deb is an ar archive of debian-binary, control.tar.gz and data.tar.gz") {
    withStaged { (dir, tmp) =>
      val server = settings.copy(serverApp = true)
      val deb = Debian.write(server, Debian.entries(dir, server, false, tmp / "gen"), tmp / "greeter.deb")
      def tarEntries(bytes: Array[Byte]): Map[String, (TarArchiveEntry, String)] =
        Using.resource(TarArchiveInputStream(GzipCompressorInputStream(java.io.ByteArrayInputStream(bytes)))) { in =>
          Iterator.continually(in.getNextEntry).takeWhile(_ != null)
            .map(e => e.getName -> (e, String(in.readAllBytes(), "UTF-8"))).toMap
        }
      val members = Using.resource(ArArchiveInputStream(os.read.inputStream(deb))) { ar =>
        Iterator.continually(ar.getNextEntry).takeWhile(_ != null).map(e => e.getName -> ar.readAllBytes()).toSeq
      }
      assertEquals(members.map(_._1), Seq("debian-binary", "control.tar.gz", "data.tar.gz"))
      assertEquals(String(members.head._2, "UTF-8"), "2.0\n")
      val control = tarEntries(members(1)._2)
      assert(control("./control")._2.contains("Package: greeter"), control.keys)
      assert(control("./conffiles")._2.contains("/etc/default/greeter"), control("./conffiles")._2)
      assert(control("./md5sums")._2.contains("  usr/share/greeter/lib/app.jar"), control("./md5sums")._2)
      assertEquals(control("./postinst")._1.getMode & 0x1ff, 0x1ed)
      val data = tarEntries(members(2)._2)
      assertEquals(data("./usr/bin/greeter")._1.getLinkName, "../share/greeter/bin/greeter")
      assertEquals(data("./usr/share/greeter/bin/greeter")._1.getMode & 0x1ff, 0x1ed)
      assertEquals(data("./usr/share/greeter/lib/app.jar")._1.getUserName, "root")
    }
  }

  test("the maintainer scripts pass shellcheck") {
    val shellcheck = sys.env.getOrElse("PATH", "").split(java.io.File.pathSeparator).map(os.Path(_) / "shellcheck")
      .find(os.isFile(_))
    assume(shellcheck.isDefined, "shellcheck is not installed")
    Debian.scripts(settings.copy(serverApp = true)).foreach { (name, content) =>
      val script = os.temp(content, suffix = s"-$name.sh")
      val result = os.proc(shellcheck.get, "-s", "sh", script).call(check = false, mergeErrIntoOut = true)
      assertEquals(result.exitCode, 0, s"$name:\n${result.out.text()}")
    }
  }
}
