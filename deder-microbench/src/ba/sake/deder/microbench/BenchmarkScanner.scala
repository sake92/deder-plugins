package ba.sake.deder.microbench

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
  * plugin does. This is a lexical scan: it understands top-level (column 0) class and trait definitions, chained
  * `package` clauses, comments and string literals, and `@Benchmark` methods inherited from classes or traits in the
  * same module. Anything it misses can be listed with the `benchmarkClasses` setting.
  */
private[microbench] object BenchmarkScanner {

  private val PackageClause = """^package\s+([A-Za-z_][\w.]*)\s*\{?\s*$""".r
  private val Modifiers =
    """^((?:(?:private|protected)(?:\[\w+\])?|final|abstract|sealed|open|case|implicit|transparent|infix)\s+)*""".r
  private val Definition = """^(class|trait)\s+([A-Za-z_]\w*)""".r
  private val BenchmarkAnnotation = """@(?:[\w.]+\.)?Benchmark\b""".r
  private val QualifiedName = """[A-Za-z_][\w.]*""".r

  /** Benchmark classes declared in the given sources, and warnings about classes that cannot be benchmarked. */
  def benchmarkClasses(sources: Seq[String]): (Seq[String], Seq[String]) = {
    val types = sources.flatMap(scan)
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
    (valid.map(_.fullName).distinct.sorted, warnings)
  }

  def scan(source: String): Seq[ScannedType] = {
    val lines = stripCommentsAndStrings(source).split("\n", -1).toVector
    val packageParts = Vector.newBuilder[String]
    val starts = lines.indices.filter(i => isTopLevelStart(lines(i)))
    starts.zipWithIndex.flatMap { (start, index) =>
      val end = if index + 1 < starts.size then starts(index + 1) else lines.size
      val firstLine = lines(start)
      firstLine match {
        case PackageClause(name) =>
          packageParts += name
          None
        case _ =>
          val segment = lines.slice(start, end).mkString("\n")
          definition(segment, packageParts.result().mkString("."))
      }
    }
  }

  private def isTopLevelStart(line: String): Boolean =
    line.nonEmpty && !line.head.isWhitespace && !line.startsWith("}") && !line.startsWith(")") &&
      !line.startsWith("end ") && line != "end"

  private def definition(segment: String, packageName: String): Option[ScannedType] = {
    val afterAnnotations = skipAnnotations(segment)
    val modifiers = Modifiers.findPrefixOf(afterAnnotations).getOrElse("")
    val rest = afterAnnotations.drop(modifiers.length)
    Definition.findPrefixMatchOf(rest).map { m =>
      val header = rest.drop(m.end)
      ScannedType(
        packageName = packageName,
        name = m.group(2),
        isTrait = m.group(1) == "trait",
        isAbstract = modifiers.split("\\s+").contains("abstract"),
        isPrivate = modifiers.split("\\s+").exists(m => m.startsWith("private") || m.startsWith("protected")),
        parents = parents(header),
        declaresBenchmark = BenchmarkAnnotation.findFirstIn(segment).isDefined
      )
    }
  }

  /** Drops leading annotations, such as `@State(Scope.Thread)`, that share a line with the definition. */
  private def skipAnnotations(text: String): String = {
    var i = 0
    var continue = true
    while continue do {
      while i < text.length && text(i).isWhitespace do i += 1
      if i < text.length && text(i) == '@' then {
        i += 1
        while i < text.length && (text(i).isLetterOrDigit || text(i) == '_' || text(i) == '.') do i += 1
        i = skipBalanced(text, i)
      } else continue = false
    }
    text.drop(i)
  }

  /** Skips consecutive balanced `(...)` and `[...]` groups starting at `start`. */
  private def skipBalanced(text: String, start: Int): Int = {
    var i = start
    while i < text.length && (text(i) == '(' || text(i) == '[') do {
      var depth = 0
      var done = false
      while i < text.length && !done do {
        text(i) match {
          case '(' | '[' => depth += 1
          case ')' | ']' =>
            depth -= 1
            if depth == 0 then done = true
          case _ =>
        }
        i += 1
      }
    }
    i
  }

  /** Simple names of the parents in a definition header: everything between the name and the body. */
  private def parents(header: String): Seq[String] = {
    val flat = new StringBuilder
    var i = 0
    var done = false
    while i < header.length && !done do {
      header(i) match {
        case '(' | '['       => i = skipBalanced(header, i)
        case '{' | ':' | '=' => done = true
        case c               =>
          flat += c
          i += 1
      }
    }
    val text = flat.result()
    val extendsAt = """\bextends\b""".r.findFirstMatchIn(text)
    extendsAt.toSeq.flatMap { m =>
      val clause = """\bderives\b""".r.split(text.drop(m.end)).head
      """\bwith\b|,""".r
        .split(clause)
        .toSeq
        .flatMap(part => QualifiedName.findFirstIn(part.trim))
        .map(_.split('.').last)
    }
  }

  /** Blanks out comments and string and character literals, keeping line breaks. */
  private[microbench] def stripCommentsAndStrings(text: String): String = {
    val out = new StringBuilder(text.length)
    def blank(from: Int, until: Int): Unit =
      (from until until).foreach(j => out += (if text(j) == '\n' then '\n' else ' '))
    var i = 0
    while i < text.length do {
      if text.startsWith("//", i) then {
        val end = text.indexOf('\n', i) match {
          case -1 => text.length
          case n  => n
        }
        blank(i, end)
        i = end
      } else if text.startsWith("/*", i) then {
        var depth = 0
        var j = i
        var done = false
        while j < text.length && !done do {
          if text.startsWith("/*", j) then { depth += 1; j += 2 }
          else if text.startsWith("*/", j) then {
            depth -= 1; j += 2
            if depth == 0 then done = true
          } else j += 1
        }
        blank(i, j)
        i = j
      } else if text.startsWith("\"\"\"", i) then {
        val close = text.indexOf("\"\"\"", i + 3)
        var end = if close == -1 then text.length else close + 3
        while end < text.length && text(end) == '"' do end += 1
        blank(i, end)
        i = end
      } else if text(i) == '"' then {
        var j = i + 1
        while j < text.length && text(j) != '"' && text(j) != '\n' do j += (if text(j) == '\\' then 2 else 1)
        val end = math.min(j + 1, text.length)
        blank(i, end)
        i = end
      } else if text(i) == '\'' && i + 2 < text.length && text(i + 2) == '\'' && text(i + 1) != '\\' then {
        blank(i, i + 3)
        i += 3
      } else if text(i) == '\'' && i + 1 < text.length && text(i + 1) == '\\' then {
        val close = text.indexOf('\'', i + 2)
        val end = if close == -1 || close - i > 8 then i + 1 else close + 1
        blank(i, end)
        i = end
      } else {
        out += text(i)
        i += 1
      }
    }
    out.result()
  }
}
