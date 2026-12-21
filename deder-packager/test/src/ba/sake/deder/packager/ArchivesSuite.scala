package ba.sake.deder.packager

import scala.jdk.CollectionConverters.*
import scala.util.Using
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream

class ArchivesSuite extends munit.FunSuite {

  private def withStaged(test: (os.Path, os.Path) => Unit): Unit = {
    val tmp = os.temp.dir()
    try {
      val dir = tmp / "stage"
      os.write(dir / "bin" / "app", "#!/bin/sh", createFolders = true, perms = "rwxr-xr-x")
      os.write(dir / "lib" / "app.jar", "jar", createFolders = true)
      test(dir, tmp)
    } finally os.remove.all(tmp)
  }

  test("zip entries are under the root directory and keep the executable bit") {
    withStaged { (dir, tmp) =>
      val zip = Archives.zip(dir, "app-1.0", tmp / "app-1.0.zip")
      Using.resource(ZipFile.builder().setPath(zip.toNIO).get()) { file =>
        val entries = file.getEntries.asScala.map(e => e.getName -> (e.getUnixMode & 0x1ff)).toMap
        assertEquals(entries("app-1.0/bin/app"), 0x1ed)
        assertEquals(entries("app-1.0/lib/app.jar"), 0x1a4)
        assert(entries.contains("app-1.0/"), entries)
      }
    }
  }

  test("tar.gz entries are under the root directory and keep the executable bit") {
    withStaged { (dir, tmp) =>
      val tgz = Archives.tgz(dir, "app-1.0", tmp / "app-1.0.tgz")
      Using.resource(TarArchiveInputStream(GzipCompressorInputStream(os.read.inputStream(tgz)))) { in =>
        val entries = Iterator.continually(in.getNextEntry).takeWhile(_ != null).map(e => e.getName -> (e.getMode & 0x1ff)).toMap
        assertEquals(entries("app-1.0/bin/app"), 0x1ed)
        assertEquals(entries("app-1.0/lib/app.jar"), 0x1a4)
      }
    }
  }
}
