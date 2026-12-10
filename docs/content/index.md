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
import "https://sake92.github.io/deder-plugins/config/deder-web-dashboard/early-access/WebDashboardPlugin.pkl" as WD

plugins {
  new WD.WebDashboardPlugin {
    // version = "1.2.3" // optionally override version
    config { // most plugins have some config

    }
  }
}
```

Versioned schemas are published automatically for every git tag.

Each plugin also has an `examples/` folder in this GitHub repository.

## Available Plugins

| Plugin | Schema |
|--------|--------|
| **[Build Info](plugins/build-info.html)** | [early-access](config/deder-build-info/early-access/BuildInfoPlugin.pkl) |
| Generates a Scala `BuildInfo` object with metadata. | |
| **[Protobuf](plugins/protobuf.html)** | [early-access](config/deder-protobuf/early-access/ProtobufPlugin.pkl) |
| Generates protobuf and gRPC code from `.proto` files. | |
| **[Web Dashboard](plugins/web-dashboard.html)** | [early-access](config/deder-web-dashboard/early-access/WebDashboardPlugin.pkl) |
| Embedded HTTP dashboard with module info and live stats. | |
| **[TUI Dashboard](plugins/tui-dashboard.html)** | — |
| Terminal-based dashboard that polls the Web Dashboard API. | |
| **[Sourcegen](plugins/sourcegen.html)** | [early-access](config/deder-sourcegen/early-access/SourcegenPlugin.pkl) |
| Generates source code from user-written Scala scripts. | |
| **[Squery](plugins/squery.html)** | [early-access](config/deder-squery/early-access/SqueryPlugin.pkl) |
| Generates Scala row models and DAOs from a JDBC database. | |
| **[Spring Boot](plugins/spring-boot.html)** | [early-access](config/deder-spring-boot/early-access/SpringBootPlugin.pkl) |
| Bundles and runs Spring Boot applications. | |
| **[Flyway](plugins/flyway.html)** | [early-access](config/deder-flyway/early-access/FlywayPlugin.pkl) |
| Runs SQL database migrations. | |
| **[OpenAPI4s](plugins/openapi4s.html)** | [early-access](config/deder-openapi4s/early-access/Openapi4sPlugin.pkl) |
| Generates editable Scala sources from OpenAPI or JSON Schema. | |
| **[JMH](plugins/jmh.html)** | [early-access](config/deder-jmh/early-access/JmhPlugin.pkl) |
| Runs Java and Scala microbenchmarks. | |
| **[Microbench](plugins/microbench.html)** | [early-access](config/deder-microbench/early-access/MicrobenchPlugin.pkl) |
| Runs benchmarks on the JVM, Scala Native and Scala.js. | |
| **[OWASP Dependency-Check](plugins/owasp-dependency-check.html)** | [early-access](config/deder-owasp-dependency-check/early-access/OwaspPlugin.pkl) |
| Scans runtime dependencies for known vulnerabilities. | |
| **[MiMa](plugins/mima.html)** | [early-access](config/deder-mima/early-access/MimaPlugin.pkl) |
| Checks binary compatibility against previous releases. | |
