package ba.sake.deder.pkl.codegen

import ba.sake.deder.pkl.config.ResolvedJavaCodegen

object CodegenCommandBuilder {

  val MainClass = "org.pkl.codegen.java.Main"

  /** Coursier declaration of the code generator; a plain Java dependency, no `::`. */
  def dependency(pklVersion: String): String = s"org.pkl-lang:pkl-codegen-java:$pklVersion"

  /** The `pkl-codegen-java` arguments, without the `java -cp ... MainClass` prefix. */
  def codegenArgs(config: ResolvedJavaCodegen, sourceModules: Seq[os.Path], outputDir: os.Path): Seq[String] = {
    val options = Seq.newBuilder[String]
    options ++= Seq("--color=never", "--output-dir", outputDir.toString)
    config.nonNullAnnotation.foreach(annotation => options += s"--non-null-annotation=$annotation")
    config.paramsAnnotation.foreach(annotation => options += s"--params-annotation=$annotation")
    if config.generateGetters then options += "--generate-getters"
    if config.generateJavadoc then options += "--generate-javadoc"
    if config.implementSerializable then options += "--implement-serializable"
    if config.addGeneratedAnnotation then options += "--add-generated-annotation"
    config.renames.foreach((from, to) => options += s"--rename=$from=$to")
    options.result() ++ sourceModules.map(_.toString)
  }

  def command(
      javaExecutable: os.Path,
      classpath: Seq[os.Path],
      config: ResolvedJavaCodegen,
      sourceModules: Seq[os.Path],
      outputDir: os.Path
  ): Seq[String] =
    Seq(javaExecutable.toString) ++ config.jvmArgs ++
      Seq("-cp", classpath.map(_.toString).mkString(java.io.File.pathSeparator), MainClass) ++
      codegenArgs(config, sourceModules, outputDir)
}
