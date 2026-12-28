package ba.sake.deder.stryker

import scala.jdk.CollectionConverters.*
import ba.sake.deder.plugins.Stryker4s

/** The plugin config of one module, from its entry in `modules`, or `defaults` if it has none. */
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
    val module = Option(config.modules.get(moduleId)).getOrElse(config.defaults)
    def strings(values: java.util.List[?]): Seq[String] = values.asScala.toSeq.map(_.toString)

    StrykerSettings(
      enabled = module.enabled,
      stryker4sVersion = module.stryker4sVersion,
      mutateModules = strings(module.mutateModules),
      mutate = strings(module.mutate),
      testFilter = strings(module.testFilter),
      reporters = strings(module.reporters),
      excludedMutations = strings(module.excludedMutations),
      thresholdHigh = module.thresholdHigh.toInt,
      thresholdLow = module.thresholdLow.toInt,
      thresholdBreak = module.thresholdBreak.toInt,
      timeoutMillis = module.timeoutMillis,
      timeoutFactor = module.timeoutFactor,
      concurrency = Option(module.concurrency).map(_.intValue)
    )
  }
}
