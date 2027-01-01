package ba.sake.deder.springboot

import org.springframework.boot.loader.tools.{Libraries, Library, LibraryScope, Repackager}

import java.io.File

/** Thin wrapper over Spring Boot's `spring-boot-loader-tools` `Repackager`, which writes the executable jar layout
  * (`BOOT-INF/classes`, `BOOT-INF/lib`, `classpath.idx`, launcher classes, `JarLauncher` manifest).
  *
  * The launcher classes are bundled inside `spring-boot-loader-tools`, so its version determines the launcher version.
  */
object SpringBootPackager {

  /** @param appJar
    *   classes and resources of the application's own module, for `BOOT-INF/classes`
    * @param libJars
    *   other modules and dependencies, in classpath order, for `BOOT-INF/lib`. Modules stay separate JARs, so files
    *   with the same path in two of them, e.g. in `META-INF/services`, don't replace each other.
    */
  def pack(target: os.Path, appJar: os.Path, libJars: Seq[os.Path], mainClass: String): Unit = {
    val repackager = new Repackager(appJar.toIO)
    repackager.setMainClass(mainClass)
    repackager.setBackupSource(false)

    val libraries: Libraries = callback =>
      libraryNames(libJars.distinct).foreach((jar, name) =>
        callback.library(new Library(name, jar.toIO, LibraryScope.RUNTIME, null, false, false, true))
      )
    os.makeDir.all(target / os.up)
    os.remove.all(target)
    repackager.repackage(target.toIO, libraries)
  }

  /** The Repackager fails when two JARs have the same file name, e.g. the same artifact and version of two groups: the
    * second one gets the name `2-<name>`.
    */
  private[springboot] def libraryNames(jars: Seq[os.Path]): Seq[(os.Path, String)] = {
    val used = scala.collection.mutable.Set.empty[String]
    jars.map { jar =>
      val name = (jar.last +: LazyList.from(2).map(i => s"$i-${jar.last}")).find(!used.contains(_)).get
      used += name
      jar -> name
    }
  }
}
