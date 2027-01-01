package ba.sake.deder.microbench

import scala.meta.{Defn, Init, Mod, Pkg, Source, Stat, Template, Term, Tree, Type, dialects}
import scala.meta.parsers.*

/** A top-level class or trait found in a Scala source file. */
private[microbench] final case class ScannedType(
    packageName: String,
    name: String,
    isTrait: Boolean,
    isAbstract: Boolean,
    isPrivate: Boolean,
    parents: Seq[String],
    declaresBenchmark: Boolean
) {
  def fullName: String = if packageName.isEmpty then name else s"$packageName.$name"
}

/** Finds benchmark classes in Scala sources without compiling them.
  *
  * Deder generates sources before compilation, so the entry point cannot be derived from compiled classes like the sbt
  * plugin does. This parses the sources with Scalameta and finds top-level classes with `@Benchmark` methods, also those
  * inherited from classes or traits in the same module. Parents are matched by their simple name, as there are no types
  * yet. Anything it misses can be listed with the `benchmarkClasses` setting.
  */
private[microbench] object BenchmarkScanner {

  /** Benchmark classes declared in the given sources (name, content), and warnings about classes that cannot be
    * benchmarked and sources that cannot be parsed.
    */
  def benchmarkClasses(sources: Seq[(String, String)]): (Seq[String], Seq[String]) = {
    val (errors, scanned) = sources.partitionMap { (name, content) =>
      scan(content).left.map(error => s"Benchmark classes of $name are not found, it cannot be parsed: $error")
    }
    val types = scanned.flatten
    val bySimpleName = types.groupBy(_.name)
    def hasBenchmarks(tpe: ScannedType, visited: Set[String]): Boolean =
      tpe.declaresBenchmark || tpe.parents.exists { parent =>
        !visited.contains(parent) &&
        bySimpleName.getOrElse(parent, Nil).exists(p => hasBenchmarks(p, visited + parent))
      }
    val candidates = types.filter(t => !t.isTrait && !t.isAbstract && hasBenchmarks(t, Set(t.name)))
    val (valid, invalid) = candidates.partition(t => t.packageName.nonEmpty && !t.isPrivate)
    val warnings = invalid.map { t =>
      if t.packageName.isEmpty then s"Benchmark class ${t.name} is ignored: benchmarks need a named package"
      else s"Benchmark class ${t.fullName} is ignored: benchmark classes must not be private"
    }
    (valid.map(_.fullName).distinct.sorted, errors ++ warnings)
  }

  /** The top-level classes and traits of a source, or the syntax error. */
  def scan(source: String): Either[String, Seq[ScannedType]] =
    dialects.Scala3(source).parse[Source] match {
      case Parsed.Success(tree)          => Right(topLevelTypes(tree.stats, Vector.empty))
      case Parsed.Error(pos, message, _) => Left(s"line ${pos.startLine + 1}: $message")
    }

  private def topLevelTypes(stats: Seq[Stat], packageParts: Vector[String]): Seq[ScannedType] =
    stats.flatMap {
      case p: Pkg        => topLevelTypes(p.body.stats, packageParts ++ nameParts(p.ref))
      case c: Defn.Class => Seq(scannedType(packageParts, c.name.value, isTrait = false, c.mods, c.templ))
      case t: Defn.Trait => Seq(scannedType(packageParts, t.name.value, isTrait = true, t.mods, t.templ))
      case _             => Seq.empty
    }

  private def scannedType(
      packageParts: Vector[String],
      name: String,
      isTrait: Boolean,
      mods: Seq[Mod],
      template: Template
  ): ScannedType =
    ScannedType(
      packageName = packageParts.mkString("."),
      name = name,
      isTrait = isTrait,
      isAbstract = mods.exists(_.isInstanceOf[Mod.Abstract]),
      isPrivate = mods.exists(m => m.isInstanceOf[Mod.Private] || m.isInstanceOf[Mod.Protected]),
      parents = template.inits.flatMap(simpleName),
      declaresBenchmark = template.body.stats.exists {
        case method: Defn.Def =>
          method.mods.collect { case a: Mod.Annot => a.init }.flatMap(simpleName).contains("Benchmark")
        case _ => false
      }
    )

  /** `Base` for `example.Base[Int](1)`. */
  private def simpleName(init: Init): Option[String] = {
    def ofType(tpe: Type): Option[String] = tpe match {
      case n: Type.Name   => Some(n.value)
      case s: Type.Select => Some(s.name.value)
      case a: Type.Apply  => ofType(a.tpe)
      case _              => None
    }
    ofType(init.tpe)
  }

  private def nameParts(ref: Tree): Vector[String] = ref match {
    case n: Term.Name   => Vector(n.value)
    case s: Term.Select => nameParts(s.qual) :+ s.name.value
    case _              => Vector.empty
  }
}
