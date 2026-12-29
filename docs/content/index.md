---
title: Deder Plugins
description: Official Deder Build Tool Plugins
pagination:
  enabled: false
layout: page.html
---

# Deder Plugins

Official plugins for the [Deder build tool](https://sake92.github.io/deder/).

## Using a Plugin

Each plugin's config schema is a [Pkl package](https://sake92.github.io/deder/reference/pkl-project.html) (needs Deder 0.28.0 or newer).
Add it to your project's `PklProject`, next to Deder's:

```pkl
amends "pkl:Project"

dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.28.0" }
  ["build-info"] { uri = "package://sake92.github.io/deder-plugins/pkl/build-info@0.9.0" }
}
```

Then import its config in `deder.pkl`, and add it in the `plugins` listing:

```pkl
import "@build-info/BuildInfoPlugin.pkl" as BI

plugins {
  new BI.BuildInfoPlugin {
    // version = "1.2.3" // optionally override version
    config { // most plugins have some config

    }
  }
}
```

A release publishes only the plugins that changed, so their latest versions can differ: each plugin's page shows its own. A plugin's package depends on the oldest Deder version it supports: a project on a newer Deder uses its own.
For Deder 0.27 and older, plugin schemas were imported from URLs, e.g. `https://sake92.github.io/deder-plugins/config/deder-build-info/v0.8.0/BuildInfoPlugin.pkl`.

Each plugin also has an `examples/` folder in this GitHub repository.

### Snapshot-only plugins

Only the most used plugins are released to Maven Central.
These are published only as snapshots:
Avro, Caliban, Header, JaCoCo, japicmp, Java Format, JMH, mdoc, missinglink, OWASP Dependency-Check, Play, Protobuf, Scoverage, Smithy4s, Sourcegen, Spring Boot, Stryker4s and Twirl.

To use a snapshot, add the Sonatype snapshots repository to your `deder.pkl`:

```pkl
repositories {
  new MavenRepository { url = "https://central.sonatype.com/repository/maven-snapshots/" }
}
```

## Available Plugins

| Plugin | Schema |
|--------|--------|
| **[Build Info](plugins/build-info.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-build-info/pkl/BuildInfoPlugin.pkl) |
| Generates a Scala object, a Java class or a `.properties` file with build metadata. | |
| **[Spring Boot](plugins/spring-boot.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-spring-boot/pkl/SpringBootPlugin.pkl) |
| Bundles and runs Spring Boot applications. | |
| **[Protobuf](plugins/protobuf.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-protobuf/pkl/ProtobufPlugin.pkl) |
| Generates protobuf and gRPC code from `.proto` files. | |
| **[Flyway](plugins/flyway.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-flyway/pkl/FlywayPlugin.pkl) |
| Runs SQL database migrations. | |
| **[JMH](plugins/jmh.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-jmh/pkl/JmhPlugin.pkl) |
| Runs Java and Scala microbenchmarks. | |
| **[OWASP Dependency-Check](plugins/owasp-dependency-check.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-owasp-dependency-check/pkl/OwaspPlugin.pkl) |
| Scans runtime dependencies for known vulnerabilities. | |
| **[MiMa](plugins/mima.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-mima/pkl/MimaPlugin.pkl) |
| Checks binary compatibility against previous releases. | |
| **[Sourcegen](plugins/sourcegen.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-sourcegen/pkl/SourcegenPlugin.pkl) |
| Generates source code from user-written Scala scripts. | |
| **[OpenAPI4s](plugins/openapi4s.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-openapi4s/pkl/Openapi4sPlugin.pkl) |
| Generates editable Scala sources from OpenAPI or JSON Schema. | |
| **[Pkl](plugins/pkl.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-pkl/pkl/PklPlugin.pkl) |
| Generates Java classes from Pkl modules. | |
| **[Squery](plugins/squery.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-squery/pkl/SqueryPlugin.pkl) |
| Generates Scala row models and DAOs from a JDBC database. | |
| **[Packager](plugins/packager.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-packager/pkl/PackagerPlugin.pkl) |
| Packages applications as zip, tar.gz, .deb and container images with launcher scripts. | |
| **[JaCoCo](plugins/jacoco.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-jacoco/pkl/JacocoPlugin.pkl) |
| Measures line, branch and instruction coverage of Java and Scala code. | |
| **[Scoverage](plugins/scoverage.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-scoverage/pkl/ScoveragePlugin.pkl) |
| Measures statement and branch coverage of Scala code. | |
| **[Microbench](plugins/microbench.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-microbench/pkl/MicrobenchPlugin.pkl) |
| Runs benchmarks on the JVM, Scala Native and Scala.js. | |
| **[Header](plugins/header.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-header/pkl/HeaderPlugin.pkl) |
| Creates and checks license headers in source files. | |
| **[japicmp](plugins/japicmp.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-japicmp/pkl/JapicmpPlugin.pkl) |
| Reports API changes since a published version. | |
| **[Java Format](plugins/java-format.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-java-format/pkl/JavaFormatPlugin.pkl) |
| Formats Java source files and sorts their imports. | |
| **[mdoc](plugins/mdoc.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-mdoc/pkl/MdocPlugin.pkl) |
| Compiles and runs the Scala code in Markdown docs. | |
| **[Smithy4s](plugins/smithy4s.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-smithy4s/pkl/Smithy4sPlugin.pkl) |
| Generates Scala code and OpenAPI specs from Smithy models. | |
| **[missinglink](plugins/missinglink.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-missinglink/pkl/MissinglinkPlugin.pkl) |
| Finds calls to classes and methods missing from the runtime classpath. | |
| **[Twirl](plugins/twirl.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-twirl/pkl/TwirlPlugin.pkl) |
| Compiles Twirl templates (HTML, text, XML, JavaScript) to Scala code. | |
| **[Play](plugins/play.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-play/pkl/PlayPlugin.pkl) |
| Compiles Play routes files and adds static assets, to build and run Play apps. | |
| **[Caliban](plugins/caliban.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-caliban/pkl/CalibanPlugin.pkl) |
| Generates Caliban GraphQL clients and server types from GraphQL schemas. | |
| **[Avro](plugins/avro.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-avro/pkl/AvroPlugin.pkl) |
| Generates Scala case classes from Avro schemas. | |
| **[Stryker4s](plugins/stryker4s.html)** | [source](https://github.com/sake92/deder-plugins/blob/main/deder-stryker4s/pkl/Stryker4sPlugin.pkl) |
| Tests the tests of Scala code with mutation testing. | |
