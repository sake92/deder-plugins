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

Add a plugin to your `deder.pkl` by importing its config, and adding it in the `plugins` listing:

```pkl
import "https://sake92.github.io/deder-plugins/config/deder-build-info/early-access/BuildInfoPlugin.pkl" as BI

plugins {
  new BI.BuildInfoPlugin {
    // version = "1.2.3" // optionally override version
    config { // most plugins have some config

    }
  }
}
```

Versioned schemas are published automatically for every git tag.

Each plugin also has an `examples/` folder in this GitHub repository.

### Snapshot-only plugins

Only the most used plugins are released to Maven Central.
These are published only as snapshots:
Caliban, Header, JaCoCo, JMH, mdoc, missinglink, OWASP Dependency-Check, Protobuf, Scoverage, Smithy4s, Sourcegen, Spring Boot and Twirl.

To use a snapshot, add the Sonatype snapshots repository to your `deder.pkl`:

```pkl
repositories {
  new MavenRepository { url = "https://central.sonatype.com/repository/maven-snapshots/" }
}
```

## Available Plugins

| Plugin | Schema |
|--------|--------|
| **[Build Info](plugins/build-info.html)** | [early-access](config/deder-build-info/early-access/BuildInfoPlugin.pkl) |
| Generates a Scala `BuildInfo` object with metadata. | |
| **[Spring Boot](plugins/spring-boot.html)** | [early-access](config/deder-spring-boot/early-access/SpringBootPlugin.pkl) |
| Bundles and runs Spring Boot applications. | |
| **[Protobuf](plugins/protobuf.html)** | [early-access](config/deder-protobuf/early-access/ProtobufPlugin.pkl) |
| Generates protobuf and gRPC code from `.proto` files. | |
| **[Flyway](plugins/flyway.html)** | [early-access](config/deder-flyway/early-access/FlywayPlugin.pkl) |
| Runs SQL database migrations. | |
| **[JMH](plugins/jmh.html)** | [early-access](config/deder-jmh/early-access/JmhPlugin.pkl) |
| Runs Java and Scala microbenchmarks. | |
| **[OWASP Dependency-Check](plugins/owasp-dependency-check.html)** | [early-access](config/deder-owasp-dependency-check/early-access/OwaspPlugin.pkl) |
| Scans runtime dependencies for known vulnerabilities. | |
| **[MiMa](plugins/mima.html)** | [early-access](config/deder-mima/early-access/MimaPlugin.pkl) |
| Checks binary compatibility against previous releases. | |
| **[Sourcegen](plugins/sourcegen.html)** | [early-access](config/deder-sourcegen/early-access/SourcegenPlugin.pkl) |
| Generates source code from user-written Scala scripts. | |
| **[OpenAPI4s](plugins/openapi4s.html)** | [early-access](config/deder-openapi4s/early-access/Openapi4sPlugin.pkl) |
| Generates editable Scala sources from OpenAPI or JSON Schema. | |
| **[Pkl](plugins/pkl.html)** | [early-access](config/deder-pkl/early-access/PklPlugin.pkl) |
| Generates Java classes from Pkl modules. | |
| **[Squery](plugins/squery.html)** | [early-access](config/deder-squery/early-access/SqueryPlugin.pkl) |
| Generates Scala row models and DAOs from a JDBC database. | |
| **[Packager](plugins/packager.html)** | [early-access](config/deder-packager/early-access/PackagerPlugin.pkl) |
| Packages applications as zip, tar.gz, .deb and container images with launcher scripts. | |
| **[JaCoCo](plugins/jacoco.html)** | [early-access](config/deder-jacoco/early-access/JacocoPlugin.pkl) |
| Measures line, branch and instruction coverage of Java and Scala code. | |
| **[Scoverage](plugins/scoverage.html)** | [early-access](config/deder-scoverage/early-access/ScoveragePlugin.pkl) |
| Measures statement and branch coverage of Scala code. | |
| **[Microbench](plugins/microbench.html)** | [early-access](config/deder-microbench/early-access/MicrobenchPlugin.pkl) |
| Runs benchmarks on the JVM, Scala Native and Scala.js. | |
| **[Header](plugins/header.html)** | [early-access](config/deder-header/early-access/HeaderPlugin.pkl) |
| Creates and checks license headers in source files. | |
| **[mdoc](plugins/mdoc.html)** | [early-access](config/deder-mdoc/early-access/MdocPlugin.pkl) |
| Compiles and runs the Scala code in Markdown docs. | |
| **[Smithy4s](plugins/smithy4s.html)** | [early-access](config/deder-smithy4s/early-access/Smithy4sPlugin.pkl) |
| Generates Scala code and OpenAPI specs from Smithy models. | |
| **[missinglink](plugins/missinglink.html)** | [early-access](config/deder-missinglink/early-access/MissinglinkPlugin.pkl) |
| Finds calls to classes and methods missing from the runtime classpath. | |
| **[Twirl](plugins/twirl.html)** | [early-access](config/deder-twirl/early-access/TwirlPlugin.pkl) |
| Compiles Twirl templates (HTML, text, XML, JavaScript) to Scala code. | |
| **[Caliban](plugins/caliban.html)** | [early-access](config/deder-caliban/early-access/CalibanPlugin.pkl) |
| Generates Caliban GraphQL clients and server types from GraphQL schemas. | |
