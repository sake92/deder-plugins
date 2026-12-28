package ba.sake.deder.stryker

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugins.Stryker4s

/** The plugin config of one module, with `defaults` and the module's override merged. */
private[stryker] final case class StrykerSettings(
    enabled: Boolean,
    stryker4sVersion: String,
    mutateModules: Seq[String],
    mutate: Seq[String],
    testFilter: Seq[String],
    reporters: Seq[String],
    excludedMutations: Seq[String],
    thresholdHigh: Int,
    thresholdLow: Int,
    thresholdBreak: Int,
    timeoutMillis: Long,
    timeoutFactor: Double,
    concurrency: Option[Int]
)

private[stryker] object StrykerSettings {

  def forModule(moduleId: String, config: Stryker4s.Stryker4sPluginConfig): StrykerSettings = {
    val defaults = config.defaults
    val module = Option(config.modules.get(moduleId))
    def pick[A](f: Stryker4s.ModuleOverride => A | Null, default: => A): A =
      module.flatMap(m => Option(f(m))).map(_.asInstanceOf[A]).getOrElse(default)
    def strings(f: Stryker4s.ModuleOverride => java.util.List[?] | Null, default: java.util.List[?]): Seq[String] =
      pick[java.util.List[?]](f, default).asScala.toSeq.map(_.toString)

    StrykerSettings(
      enabled = pick(_.enabled, java.lang.Boolean.valueOf(defaults.enabled)).booleanValue,
      stryker4sVersion = pick(_.stryker4sVersion, defaults.stryker4sVersion),
      mutateModules = strings(_.mutateModules, defaults.mutateModules),
      mutate = strings(_.mutate, defaults.mutate),
      testFilter = strings(_.testFilter, defaults.testFilter),
      reporters = strings(_.reporters, defaults.reporters),
      excludedMutations = strings(_.excludedMutations, defaults.excludedMutations),
      thresholdHigh = pick(_.thresholdHigh, java.lang.Long.valueOf(defaults.thresholdHigh)).intValue,
      thresholdLow = pick(_.thresholdLow, java.lang.Long.valueOf(defaults.thresholdLow)).intValue,
      thresholdBreak = pick(_.thresholdBreak, java.lang.Long.valueOf(defaults.thresholdBreak)).intValue,
      timeoutMillis = pick(_.timeoutMillis, java.lang.Long.valueOf(defaults.timeoutMillis)).longValue,
      timeoutFactor = pick(_.timeoutFactor, java.lang.Double.valueOf(defaults.timeoutFactor)).doubleValue,
      concurrency = Option(pick(_.concurrency, defaults.concurrency)).map(_.intValue)
    )
  }
}
