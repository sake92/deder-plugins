package ba.sake.deder.stryker

import java.io.File
import java.lang.annotation.Annotation
import java.net.{URL, URLClassLoader}
import sbt.testing.{AnnotatedFingerprint, Fingerprint, Framework, SubclassFingerprint}
import scala.util.Try
import stryker4s.log.Logger
import stryker4s.testrunner.api

/** Deder gives the names of the test classes. Stryker4s' test runner also needs each one's framework and fingerprint
  * (what makes it a test class), so those are looked up again here.
  */
private[stryker] object TestDiscovery {

  def discover(frameworks: Seq[String], suites: Seq[String], classpath: Seq[String])(using
      log: Logger
  ): Seq[api.TestGroup] = {
    val urls = classpath.map(File(_).toURI.toURL).toArray[URL]
    val loader = URLClassLoader(urls, MutatedCompiler.sharing("sbt.testing."))
    try {
      val groups = frameworks.distinct.flatMap(loadFramework(_, loader)).map { framework =>
        val fingerprints = framework.fingerprints.toSeq
        val tasks = suites.flatMap { suite =>
          fingerprints.find(matches(suite, _, loader)).map { fingerprint =>
            api.TaskDefinition(suite, toApi(fingerprint), explicitlySpecified = false, Seq(api.SuiteSelector()))
          }
        }
        api.TestGroup(framework.getClass.getName, tasks)
      }
      val missing = suites.diff(groups.flatMap(_.taskDefs.map(_.fullyQualifiedName)))
      if missing.nonEmpty then log.warn(s"Stryker4s cannot run these tests: ${missing.mkString(", ")}")
      groups.filter(_.taskDefs.nonEmpty)
    } finally loader.close()
  }

  private def loadFramework(name: String, loader: ClassLoader): Option[Framework] =
    load(name, loader).map(_.getDeclaredConstructor().newInstance().asInstanceOf[Framework])

  private def matches(suite: String, fingerprint: Fingerprint, loader: ClassLoader): Boolean = fingerprint match {
    case f: SubclassFingerprint =>
      suiteClass(suite, f.isModule, loader).exists { cls =>
        load(f.superclassName, loader).exists(_.isAssignableFrom(cls))
      }
    case f: AnnotatedFingerprint =>
      suiteClass(suite, f.isModule, loader).exists { cls =>
        load(f.annotationName, loader).exists { annotation =>
          val annotationClass = annotation.asInstanceOf[Class[Annotation]]
          cls.isAnnotationPresent(annotationClass) ||
          (cls.getMethods ++ cls.getDeclaredMethods).exists(_.isAnnotationPresent(annotationClass))
        }
      }
    case _ => false
  }

  /** Names of `object`s are without their `$`. */
  private def suiteClass(suite: String, isModule: Boolean, loader: ClassLoader): Option[Class[?]] =
    load(if isModule then s"$suite$$" else suite, loader)

  private def load(name: String, loader: ClassLoader): Option[Class[?]] =
    Try(Class.forName(name, false, loader)).toOption

  private def toApi(fingerprint: Fingerprint): api.Fingerprint = fingerprint match {
    case f: SubclassFingerprint =>
      api.SubclassFingerprint(f.isModule, f.superclassName, f.requireNoArgConstructor)
    case f: AnnotatedFingerprint => api.AnnotatedFingerprint(f.isModule, f.annotationName)
    case other                   => throw IllegalArgumentException(s"Unknown fingerprint type: $other")
  }
}
