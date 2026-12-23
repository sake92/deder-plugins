package ba.sake.deder.smithy4s

import scala.util.Try

/** Builds the Smithy4s CLI `generate` command. Pure, so it can be tested without running the CLI. */
private[smithy4s] object Smithy4sCodegen {

  val mainClass = "smithy4s.codegen.cli.Main"

  def cliDependency(version: String): String =
    s"com.disneystreaming.smithy4s:smithy4s-codegen-cli_2.13:$version"

  /** Arguments of `smithy4s generate`: inputs are directories or `.smithy` files, local jars carry upstream specs. */
  def generateArgs(
      settings: Smithy4sSettings,
      inputs: Seq[os.Path],
      sourceOut: os.Path,
      resourceOut: os.Path,
      localJars: Seq[os.Path],
      smithyBuild: Option[os.Path]
  ): Seq[String] = {
    val skips =
      Option.unless(settings.generateOpenApi)("openapi").toSeq ++ Option.unless(settings.smithyLibrary)("resource")
    Seq("generate", "--output", sourceOut.toString, "--resource-output", resourceOut.toString) ++
      skips.flatMap(skip => Seq("--skip", skip)) ++
      listOption("--local-jars", localJars.map(_.toString)) ++
      listOption("--transformers", settings.transformers) ++
      smithyBuild.toSeq.flatMap(path => Seq("--smithy-build", path.toString)) ++
      settings.extraArgs ++
      inputs.map(_.toString)
  }

  /** The Smithy file Smithy4s reads its wildcard type argument from, `?` or `_` depending on what the compiler accepts.
    */
  def wildcardMetadata(wildcardArgument: String): String =
    s"""$$version: "2"
       |metadata smithy4sWildcardArgument = "$wildcardArgument"
       |""".stripMargin

  /** `?` where `_` is deprecated (Scala 3.1+) or where the options make `?` valid, `_` otherwise. Same as the Mill
    * plugin.
    */
  def wildcardArgument(scalaVersion: String, scalacOptions: Seq[String]): String = {
    val parts = scalaVersion.split("[.+-]").map(p => Try(p.toInt).toOption)
    def part(i: Int) = parts.lift(i).flatten
    val sourceFuture =
      scalacOptions.contains("-source:future") || scalacOptions.sliding(2).contains(Seq("-source", "future"))
    val underscorePlaceholders = scalacOptions.contains("-P:kind-projector:underscore-placeholders")
    (part(0), part(1), part(2)) match {
      case (Some(3), Some(minor), _) if minor >= 1                                   => "?"
      case (Some(3), _, _) if sourceFuture                                           => "?"
      case (Some(2), Some(13), Some(patch)) if patch >= 5 && underscorePlaceholders  => "?"
      case (Some(2), Some(12), Some(patch)) if patch >= 14 && underscorePlaceholders => "?"
      case _                                                                         => "_"
    }
  }

  private def listOption(flag: String, values: Seq[String]): Seq[String] =
    if values.isEmpty then Seq.empty else Seq(flag, values.mkString(","))
}
