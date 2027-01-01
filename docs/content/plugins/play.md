---
title: Play
description: Build and run Play Framework apps
pagination:
  enabled: false
layout: page.html
---

# Play

Builds [Play Framework](https://www.playframework.com/) 3.0 apps, with Scala 2.13 or 3. It compiles `conf/routes` to Scala code and puts the files of `public/` on the classpath, like Play's sbt plugin does. The [Twirl plugin](twirl.html) compiles the templates.

Add both packages to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)). The Play plugin is not in a release yet; replace `<version>` with the first one that has it:

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["play"] { uri = "package://sake92.github.io/deder-plugins/pkl/play@<version>" }
  ["twirl"] { uri = "package://sake92.github.io/deder-plugins/pkl/twirl@<version>" }
}
```

Both plugins are [published only as snapshots](../index.html), so your `deder.pkl` also needs the Sonatype snapshots repository.

A Play app with the usual layout (`app/`, `conf/`, `public/` and `test/`):

```pkl
amends "@deder/DederProject.pkl"

import "@play/PlayPlugin.pkl" as Play
import "@twirl/TwirlPlugin.pkl" as T

local const playVersion = "3.0.12"

plugins {
  new Play.PlayPlugin {}
  new T.TwirlPlugin {
    config {
      modules {
        ["web"] {
          inputDirs { "app" }
          // the same imports as Play's sbt plugin
          imports {
            "models._"
            "controllers._"
            "play.api.i18n._"
            "views.%format%._"
            "play.api.templates.PlayMagic._"
            "play.api.mvc._"
            "play.api.data._"
          }
          constructorAnnotations { "@javax.inject.Inject()" }
        }
      }
    }
  }
}

local const app = new ScalaModule {
  id = "web"
  root = "."
  scalaVersion = "3.9.0"
  sources = new { "app" }
  resources = new { "conf" }
  // Play generates a routes.java that uses generated Scala classes
  compileOrder = "mixed"
  mainClass = "play.core.server.ProdServerStart"
  deps {
    "org.playframework::play-guice:\(playVersion)"
    "org.playframework::play-pekko-http-server:\(playVersion)"
    "org.playframework::play-logback:\(playVersion)"
  }
}

modules {
  app
  new ScalaTestModule {
    id = "web-test"
    root = "."
    scalaVersion = app.scalaVersion
    sources = new { "test" }
    resources = new {}
    moduleDeps { app }
    deps {
      "org.scalatestplus.play::scalatestplus-play:7.0.2"
    }
  }
}
```

Notes on the module:

- `compileOrder = "mixed"` is needed because Play generates a `routes.java` that uses generated Scala classes. The plugin warns when it is missing. You can also set `reverseRouter = false`.
- Play needs a server: `play-pekko-http-server` or `play-netty-server`.
- For a Java app, set `routesImports { "play.libs.F" }`, and use the template imports of [Play's Java plugin](https://github.com/playframework/playframework/blob/3.0.x/dev-mode/play-build-link/src/main/java/play/TemplateImports.java) in the Twirl plugin.

## Running

```sh
deder exec -t run -m web          # http://localhost:9000
deder exec -t run -m web --watch  # restarts the app when a file changes
PLAY_HTTP_PORT=9001 deder exec -t run -m web
```

The app runs in Play's production mode, so `conf/application.conf` needs a secret. Turn off the PID file too, or the app will not start again after it was killed:

```
play.http.secret.key = "only-for-development-change-me-in-production"
play.http.secret.key = ${?APPLICATION_SECRET}
play.server.pidfile.path = "/dev/null"
```

To package the app as a zip, a `.deb` or a container image, add the [Packager plugin](packager.html).

## Tasks

| Task | What it does |
|------|--------------|
| `playRoutesFiles` | Lists the routes files: `routes` and `*.routes`, directly in `routesDirs`. |
| `playRoutes` | Compiles them and adds the generated code to the module's sources. Cached. |
| `playAssetsFiles` | Lists the files in `assetsDirs`, without hidden ones. |
| `playAssets` | Adds them to the module's resources, in `public/`. Only for modules that depend on Play. Cached. |
| `playConfig` | The module's merged config. It exists so that a config change runs the other tasks again. |

They exist for Scala modules, not for their test modules. The routes compiler runs in the Deder server, in its own classloader, and its JARs never reach your classpath. An error in a routes file fails the build with its file, line and column.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `routesImports { ... }` adds to the default, `routesImports = new Listing { ... }` replaces it. Paths are relative to the module root.

| Field | Default | Purpose |
|-------|---------|---------|
| `enabled` | `true` | Use the plugin for this module. |
| `playVersion` | `"3.0.12"` | Routes compiler version. Keep it equal to your Play version. |
| `routesDirs` | `{ "conf" }` | Directories with routes files. |
| `routesImports` | `{ "controllers.Assets.Asset" }` | Imports added to the generated routers. |
| `reverseRouter` | `true` | Generate the reverse router, e.g. `routes.HomeController.index()`. |
| `jsReverseRouter` | `true` | Generate the JavaScript reverse router. |
| `namespaceReverseRouter` | `false` | Put the reverse router in the package of its routes file, e.g. `admin.controllers.routes` for `admin.routes`. |
| `assetsDirs` | `{ "public" }` | Directories with static files. |

## Not supported

- Play's development mode: reloading on a browser refresh, and compile errors shown in the browser. `run --watch` restarts the whole app instead.
- sbt-web asset processing: LESS, minification, digests, gzip, and WebJars extracted to `public/lib`.
- Reverse routes aggregated from several modules (`playAggregateReverseRoutes` in sbt).
