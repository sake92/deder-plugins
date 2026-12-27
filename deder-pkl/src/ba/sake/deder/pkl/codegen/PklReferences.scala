package ba.sake.deder.pkl.codegen

import scala.jdk.CollectionConverters.*
import org.pkl.parser.{BaseParserVisitor, Parser, ParserError}
import org.pkl.parser.syntax.{Expr, ExtendsOrAmendsClause, ImportClause, StringPart}

/** A URI in a Pkl module that points to another module or resource.
  * @param isGlob
  *   true for `import*` and `read*`
  */
case class PklReference(uri: String, isGlob: Boolean)

object PklReferences {

  /** What a module imports, amends, extends and reads, found with Pkl's own parser. It only parses: nothing is
    * evaluated, resolved or downloaded, unlike with `org.pkl.core.Analyzer`, which also fails on a missing import and
    * ignores reads.
    *
    * Empty for a module with a syntax error: the code generator reports those.
    */
  def parse(source: String): Seq[PklReference] =
    try new Parser().parseModule(source).accept(Collector)
    catch case _: ParserError => Seq.empty

  private object Collector extends BaseParserVisitor[Seq[PklReference]] {

    override protected def defaultValue(): Seq[PklReference] = Seq.empty

    override protected def aggregateResult(a: Seq[PklReference], b: Seq[PklReference]): Seq[PklReference] = a ++ b

    override def visitExtendsOrAmendsClause(clause: ExtendsOrAmendsClause): Seq[PklReference] =
      Seq(PklReference(clause.getUrl.getString, isGlob = false))

    override def visitImportClause(clause: ImportClause): Seq[PklReference] =
      Seq(PklReference(clause.getImportStr.getString, clause.isGlob))

    override def visitImportExpr(expr: Expr.ImportExpr): Seq[PklReference] =
      Seq(PklReference(expr.getImportStr.getString, expr.isGlob))

    override def visitReadExpr(expr: Expr.ReadExpr): Seq[PklReference] =
      constantString(expr.getExpr) match {
        case Some(uri) => Seq(PklReference(uri, expr.getReadType == Expr.ReadType.GLOB))
        case None      => super.visitReadExpr(expr) // computed, e.g. read("\(name).txt"): only known when evaluated
      }

    private def constantString(expr: Expr): Option[String] =
      expr match {
        case string: Expr.SingleLineStringLiteralExpr =>
          val parts = string.getParts.asScala.toSeq
          val chars = parts.collect { case part: StringPart.StringChars => part.getString }
          Option.when(chars.size == parts.size)(chars.mkString)
        case _ => None
      }
  }
}
