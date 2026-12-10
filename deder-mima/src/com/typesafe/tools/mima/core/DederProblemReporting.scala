package com.typesafe.tools.mima.core

/** Exposes MiMa's `private[mima]` ProblemReporting, so versioned filters behave exactly like in sbt-mima. */
object DederProblemReporting {
  def isReported(
      version: String,
      filters: Seq[Problem => Boolean],
      versionedFilters: Map[String, Seq[Problem => Boolean]]
  )(problem: Problem): Boolean =
    ProblemReporting.isReported(version, filters, versionedFilters)(problem)
}
