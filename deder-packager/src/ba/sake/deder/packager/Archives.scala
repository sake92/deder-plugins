package ba.sake.deder.packager

import java.io.{BufferedOutputStream, OutputStream}
import java.nio.file.attribute.PosixFilePermission
import scala.util.Using
import org.apache.commons.compress.archivers.ArchiveOutputStream
import org.apache.commons.compress.archivers.tar.{TarArchiveEntry, TarArchiveOutputStream}
import org.apache.commons.compress.archivers.zip.{ZipArchiveEntry, ZipArchiveOutputStream}
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream

/** Zip and tar.gz archives of a staged package. Entries are sorted and keep whether a file is executable, so the
  * launchers stay runnable after unpacking.
  */
object Archives {

  private val FileMode = 0x81a4 // regular file, rw-r--r--
  private val ExecutableMode = 0x81ed // regular file, rwxr-xr-x
  private val DirMode = 0x41ed // directory, rwxr-xr-x

  /** Files and directories of `dir`, with their path in the archive: under `rootName/`. */
  private def entries(dir: os.Path, rootName: String): Seq[(os.Path, String)] =
    os.walk(dir).sorted.map(p => p -> (rootName +: p.relativeTo(dir).segments).mkString("/"))

  private[packager] def isExecutable(file: os.Path): Boolean =
    os.isFile(file) && os.perms(file).contains(PosixFilePermission.OWNER_EXECUTE)

  def zip(dir: os.Path, rootName: String, target: os.Path): os.Path = {
    os.remove(target, checkExists = false)
    Using.resource(ZipArchiveOutputStream(target.toNIO)) { out =>
      write(out, dir, rootName) { (path, name) =>
        val entry = ZipArchiveEntry(if os.isDir(path) then name + "/" else name)
        entry.setUnixMode(if os.isDir(path) then DirMode else if isExecutable(path) then ExecutableMode else FileMode)
        entry
      }
    }
    target
  }

  def tgz(dir: os.Path, rootName: String, target: os.Path): os.Path = {
    os.remove(target, checkExists = false)
    Using.resource(os.write.outputStream(target)) { file =>
      Using.resource(TarArchiveOutputStream(GzipCompressorOutputStream(BufferedOutputStream(file)))) { out =>
        out.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
        write(out, dir, rootName) { (path, name) =>
          val entry = TarArchiveEntry(if os.isDir(path) then name + "/" else name)
          entry.setMode(if os.isDir(path) then DirMode else if isExecutable(path) then ExecutableMode else FileMode)
          if os.isFile(path) then entry.setSize(os.size(path))
          entry
        }
      }
    }
    target
  }

  private def write[E <: org.apache.commons.compress.archivers.ArchiveEntry](
      out: ArchiveOutputStream[E],
      dir: os.Path,
      rootName: String
  )(entry: (os.Path, String) => E): Unit = {
    val root = entry(dir, rootName)
    out.putArchiveEntry(root)
    out.closeArchiveEntry()
    entries(dir, rootName).foreach { (path, name) =>
      out.putArchiveEntry(entry(path, name))
      if os.isFile(path) then Using.resource(os.read.inputStream(path))(_.transferTo(out: OutputStream))
      out.closeArchiveEntry()
    }
    out.finish()
  }
}
