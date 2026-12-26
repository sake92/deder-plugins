# Deder missinglink plugin

Finds calls to classes and methods that are missing from a module's runtime classpath, using [missinglink](https://github.com/spotify/missinglink). Such calls compile fine, then fail at runtime with `NoSuchMethodError` or `NoClassDefFoundError`, usually because dependency resolution picked a different version of a library than the one your code (or a dependency) was built against. Inspired by [mill-missinglink](https://github.com/hoangmaihuy/mill-missinglink).

```pkl
import "@missinglink/MissinglinkPlugin.pkl" as ML

plugins {
  new ML.MissinglinkPlugin {}
}
```

Run `deder exec -t missinglinkCheck` (optionally with `-m <module-id>`). The task fails when it finds conflicts, unless `failOnConflicts = false`.

`defaults` and `modules["module-id"]` support `enabled`, `failOnConflicts`, `scanDependencies`, `ignoreSourcePackages`, `targetSourcePackages`, `ignoreDestinationPackages`, `targetDestinationPackages` and `excludedDependencies`.

missinglink-core is bundled (currently 0.2.11) and runs in-process.
