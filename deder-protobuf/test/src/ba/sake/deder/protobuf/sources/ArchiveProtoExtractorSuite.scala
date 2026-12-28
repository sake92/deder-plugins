package ba.sake.deder.protobuf.sources

import java.util.zip.{ZipEntry, ZipOutputStream}
import munit.FunSuite

class ArchiveProtoExtractorSuite extends FunSuite {

  test("extracts only the .proto files") {
    val dir = os.temp.dir(prefix = "protobuf-archive")
    val jar = archive(dir, "a/b.proto", "a/B.class")

    val roots = ArchiveProtoExtractor.extractArchives(Seq(jar), dir / "out")

    assertEquals(roots.flatMap(root => os.walk(root).filter(os.isFile).map(_.subRelativeTo(root))), Seq(os.sub / "a" / "b.proto"))
  }

  test("rejects entries that leave the output directory") {
    val dir = os.temp.dir(prefix = "protobuf-archive")
    val jar = archive(dir, "../../ESCAPED.proto")

    val error = intercept[IllegalArgumentException](ArchiveProtoExtractor.extractArchives(Seq(jar), dir / "out"))

    assert(error.getMessage.contains("ESCAPED.proto"), error.getMessage)
    assert(!os.exists(dir / "ESCAPED.proto"))
  }

  private def archive(dir: os.Path, entries: String*): os.Path = {
    val jar = dir / "protos.jar"
    val out = ZipOutputStream(os.write.outputStream(jar))
    try
      entries.foreach { name =>
        out.putNextEntry(ZipEntry(name))
        out.write("syntax = \"proto3\";".getBytes)
        out.closeEntry()
      }
    finally out.close()
    jar
  }
}
