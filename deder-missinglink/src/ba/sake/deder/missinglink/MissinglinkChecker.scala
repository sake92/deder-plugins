package ba.sake.deder.missinglink

import java.io.{File, FileInputStream}
import scala.jdk.CollectionConverters.*
import scala.util.Using
import com.spotify.missinglink.Conflict.ConflictCategory
import com.spotify.missinglink.datamodel.{Artifact, ArtifactBuilder, ArtifactName, ClassTypeDescriptor, DeclaredClass}
import com.spotify.missinglink.{ArtifactLoader, Conflict, ConflictChecker, Java9ModuleLoader}

final case class CheckResult(conflicts: Seq[Conflict], totalBeforeFilters: Int, filterNotes: Seq[String])

/** Runs missinglink in-process. Independent of Deder so it can be unit tested on plain class directories. */
object MissinglinkChecker {

  /** JDK classes of the JVM running the check, loaded once: reading every module is slow. */
  private lazy val jdkArtifacts: Seq[Artifact] =
    Java9ModuleLoader.getJava9ModuleArtifacts((_, _) => ()).asScala.toSeq

  def check(
      classes: os.Path,
      classpath: Seq[os.Path],
      config: ResolvedMissinglinkConfig,
      debug: String => Unit = _ => ()
  ): CheckResult = {
    val loader = new ArtifactLoader
    val entries = classpath.distinct.filter(p => os.isDir(p) || (os.isFile(p) && p.last.endsWith(".jar")))
    val loaded = entries.map { p =>
      debug(s"loading artifact $p")
      p -> loader.load(p.toIO)
    }
    val checked = loaded.collect { case (p, a) if !config.excludedDependencies.exists(_.matches(p)) => a }
    val all = loaded.map(_._2) ++ jdkArtifacts

    val project =
      if config.scanDependencies then projectArtifact(checked.flatMap(_.classes.asScala).toMap)
      else projectArtifact(loadClasses(classes))

    val conflicts = new ConflictChecker().check(project, checked.asJava, all.asJava).asScala.toSeq
    filter(conflicts, config)
  }

  def filter(conflicts: Seq[Conflict], config: ResolvedMissinglinkConfig): CheckResult = {
    val notes = Seq.newBuilder[String]
    def step(
        input: Seq[Conflict],
        filters: Seq[PackageFilterSpec],
        label: String,
        keep: Boolean => Boolean,
        side: Conflict => ClassTypeDescriptor
    ): Seq[Conflict] =
      if filters.isEmpty then input
      else {
        val out = input.filter(c => keep(filters.exists(_.matches(packageOf(side(c))))))
        val dropped = input.size - out.size
        if dropped > 0 then notes += s"$dropped conflict(s) left out by $label"
        out
      }
    val source = (c: Conflict) => c.dependency.fromClass
    val target = (c: Conflict) => c.dependency.targetClass
    val result = Seq[Seq[Conflict] => Seq[Conflict]](
      step(_, config.ignoreSourcePackages, "ignoreSourcePackages", !_, source),
      step(_, config.targetSourcePackages, "targetSourcePackages", identity, source),
      step(_, config.ignoreDestinationPackages, "ignoreDestinationPackages", !_, target),
      step(_, config.targetDestinationPackages, "targetDestinationPackages", identity, target)
    ).foldLeft(conflicts)((acc, f) => f(acc))
    CheckResult(result, conflicts.size, notes.result())
  }

  private[missinglink] def packageOf(descriptor: ClassTypeDescriptor): String = {
    val className = descriptor.getClassName.replace('/', '.')
    val i = className.lastIndexOf('.')
    if i < 0 then "" else className.substring(0, i)
  }

  private def projectArtifact(classes: Map[ClassTypeDescriptor, DeclaredClass]): Artifact =
    new ArtifactBuilder().name(new ArtifactName("project")).classes(classes.asJava).build()

  private def loadClasses(dir: os.Path): Map[ClassTypeDescriptor, DeclaredClass] =
    if !os.isDir(dir) then Map.empty
    else
      os.walk(dir)
        .filter(p => os.isFile(p) && p.ext == "class")
        .map(p => Using.resource(new FileInputStream(p.toIO))(com.spotify.missinglink.ClassLoader.load))
        .map(c => c.className -> c)
        .toMap

  private val categoryDescriptions = Map(
    ConflictCategory.CLASS_NOT_FOUND -> "Class being called not found",
    ConflictCategory.METHOD_SIGNATURE_NOT_FOUND -> "Method being called not found"
  )

  /** Groups conflicts by category, artifact and calling class, like the missinglink Maven plugin does. */
  def format(conflicts: Seq[Conflict]): String = {
    val lines = Seq.newBuilder[String]
    for (category, inCategory) <- conflicts.groupBy(_.category).toSeq.sortBy(_._1.ordinal) do {
      lines += s"Category: ${categoryDescriptions.getOrElse(category, category.name.replace('_', ' '))}"
      for (artifact, inArtifact) <- inCategory.groupBy(_.usedBy.name).toSeq.sortBy(_._1) do {
        lines += s"  In artifact: $artifact"
        for (cls, inClass) <- inArtifact.groupBy(_.dependency.fromClass.toString).toSeq.sortBy(_._1) do {
          lines += s"    In class: $cls"
          inClass.foreach { c =>
            val dep = c.dependency
            val line = if dep.fromLineNumber != 0 then s":${dep.fromLineNumber}" else ""
            lines += s"      In method:  ${dep.fromMethod.prettyWithoutReturnType}$line"
            lines += s"      ${dep.describe}"
            lines += s"      Problem: ${c.reason}"
            if c.existsIn != ConflictChecker.UNKNOWN_ARTIFACT_NAME then lines += s"      Found in: ${c.existsIn.name}"
          }
        }
      }
    }
    lines.result().mkString("\n")
  }
}
