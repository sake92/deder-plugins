---
title: Twirl
description: Compile Twirl templates to Scala code
pagination:
  enabled: false
layout: page.html
---

# Twirl

Compiles [Twirl](https://github.com/playframework/twirl) templates to Scala code, like sbt-twirl and Mill's Twirl module do. Twirl is the template engine of Play, and you can also use it on its own, e.g. for HTML pages or emails.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["twirl"] { uri = "package://sake92.github.io/deder-plugins/pkl/twirl@0.10.0" }
}
```

```pkl
import "@twirl/TwirlPlugin.pkl" as T

plugins {
  new T.TwirlPlugin {}
}

modules {
  new ScalaModule {
    id = "web"
    scalaVersion = "3.9.0"
    deps {
      "org.playframework.twirl::twirl-api:2.0.9"
    }
  }
}
```

Put your templates in the module's `twirl/` directory (`src/main/twirl/` with the Maven layout). There is nothing to run by hand: `compile` generates the code first, and generates it again only when a template or the config changes.

A template's package comes from its directory and its extension. `twirl/views/index.scala.html` becomes `views.html.index`:

```html
@(title: String, items: Seq[String])
<h1>@title</h1>
<ul>
@for(item <- items) {
  <li>@item</li>
}
</ul>
```

```scala
val page: play.twirl.api.Html = views.html.index("Hello", Seq("one", "<two>"))
println(page.body) // <two> is escaped as &lt;two&gt;
```

The plugin doesn't add Twirl libraries to your module. Add `twirl-api`, or Play, which depends on it. The plugin warns when the module has neither.

## Tasks

| Task | What it does |
|------|--------------|
| `twirlSourceFiles` | Lists the templates in `inputDirs`: files named `<name>.scala.<extension>`, for an extension of `formats`. |
| `twirlGenerate` | Compiles the templates and adds the generated Scala code to the module's sources. Cached. |
| `twirlConfig` | The module's merged config and Scala version. It exists so that a config change regenerates the code. |

They exist for Scala and Scala.js modules, and their test modules. Twirl isn't published for Scala Native. Generated files go to `.deder/out/<module>/twirlGenerate/`.

## How it works

- The Twirl compiler (`twirl-compiler_3`, version `twirlVersion`) runs in the Deder server, in its own classloader. Its JARs never reach your classpath.
- It generates Scala 3 code for Scala 3 modules, and Scala 2 code for Scala 2.12 and 2.13 modules.
- Every template gets Twirl's default imports (`play.twirl.api.Html`, `Txt`, ... and the Twirl helpers), then the ones in `imports`.
- A template error fails the build with its file, line and column, e.g. `twirl/views/index.scala.html:3:1: Expected '}' but found 'EOF'`.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets: `imports { ... }` adds to the default, `imports = new Listing { ... }` replaces it. Paths are relative to the module root.

| Field | Default | Purpose |
|-------|---------|---------|
| `enabled` | `true` | Compile templates for this module. |
| `twirlVersion` | `"2.0.9"` | Twirl compiler version. Keep it equal to your `twirl-api` version. |
| `inputDirs` | `{}` | Directories with templates. Empty means `twirl`, or `src/main/twirl` / `src/test/twirl` with the Maven layout. |
| `imports` | `{}` | Imports added to every template. `%format%` is replaced by the template's extension, e.g. `views.%format%._`. |
| `formats` | `{}` | Extensions and their format classes, added to the defaults or replacing them: `html`, `txt`, `xml` and `js`. |
| `constructorAnnotations` | `{}` | Annotations on the constructor of templates that declare one with `@this(...)`, e.g. `@javax.inject.Inject()`. |

### Play

Play keeps its templates next to the code in `app/`, and its sbt plugin adds some imports. To compile the templates of a Play app the same way:

```pkl
plugins {
  new T.TwirlPlugin {
    config {
      defaults {
        inputDirs { "app" }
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
```

That covers the templates only. The [Play plugin](play.html) compiles the routes and adds the static files.

### Custom formats

```pkl
plugins {
  new T.TwirlPlugin {
    config {
      defaults {
        formats { ["csv"] = "my.formats.CsvFormat" }
      }
    }
  }
}
```

`report.scala.csv` then becomes `views.csv.report`, built with `my.formats.CsvFormat`.
