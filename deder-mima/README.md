# Deder MiMa plugin

Checks binary compatibility of Java and Scala (JVM, Scala.js, Scala Native) modules against previously published versions, using [MiMa](https://github.com/lightbend-labs/mima). Inspired by [mill-mima](https://github.com/lolgab/mill-mima).

```pkl
import "resources/MimaPlugin.pkl" as MiMa

plugins {
  new MiMa.MimaPlugin {
    config {
      defaults {
        previousVersions { "1.0.0"; "1.1.0" }
        binaryIssueFilters {
          new MiMa.ProblemFilter { problem = "Problem"; name = "com.example.internal.*" }
        }
      }
    }
  }
}
```

Run `deder exec -t mimaReportBinaryIssues` (optionally with `-m <module-id>`). The task fails when problems are found and prints a ready-to-paste `ProblemFilter` for each one.

Previous artifacts are derived from the module's `pomSettings` (`groupId`, suffixed `artifactId`) plus each entry of `previousVersions`, and resolved non-transitively from the project's repositories. Set `previousArtifacts` (e.g. `"com.example::old-name:0.9.0"`) when the coordinates changed. Modules without previous versions are skipped.

`defaults` and `modules["module-id"]` support `enabled`, `previousVersions`, `previousArtifacts`, `checkDirection` (`backward`, `forward`, `both`), `binaryIssueFilters`, `backwardIssueFilters`, `forwardIssueFilters`, `excludeAnnotations` and `reportSignatureProblems`. Versioned filters are keyed by version and apply when checking against that version or an older one, like in sbt-mima.

MiMa core is bundled (currently 1.2.1) and runs in-process.
