---
title: Flyway
description: Flyway plugin tasks and schema
pagination:
  enabled: false
layout: page.html
---

# Flyway

Runs [Flyway](https://flywaydb.org) Community SQL migrations for Java and Scala modules (not test modules).

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["flyway"] { uri = "package://sake92.github.io/deder-plugins/pkl/flyway@0.10.0" }
}
```

```pkl
import "@flyway/FlywayPlugin.pkl" as FW

plugins {
  new FW.FlywayPlugin {
    config {
      defaults {
        url = "jdbc:postgresql://localhost/app"
        user = "app"
        password = read?("env:DB_PASSWORD") ?? ""
        jdbcDeps {
          "org.postgresql:postgresql:42.7.4"
          "org.flywaydb:flyway-database-postgresql:13.15.0"
        }
      }
    }
  }
}
```

The plugin uses Flyway 13.15.0. Flyway's database modules, like `flyway-database-postgresql`, must have the same version.

Secrets are plain Pkl values; use `read?("env:...")` to read them from environment variables.

Defaults:
```pkl
enabled = true
url = ""
user = ""
password = ""
locations { "classpath:db/migration" }
schemas {}
jdbcDeps {}
cleanDisabled = true // flywayClean fails unless false
```

Modules without a `url` are skipped, so set it in `modules["module-id"]` to run migrations for a single module. Relative `filesystem:` locations resolve against the project root. Only SQL migrations are supported.

## Schema

- [source](https://github.com/sake92/deder-plugins/blob/main/deder-flyway/pkl/FlywayPlugin.pkl), published as the Pkl package `package://sake92.github.io/deder-plugins/pkl/flyway@<version>`

## Tasks

- `flywayMigrate`, `flywayInfo`, `flywayValidate`, `flywayBaseline`, `flywayRepair`
- `flywayClean` drops all objects in the configured schemas, requires `cleanDisabled = false`
- `flywayConfig`: a hash of the module's merged config; it exists so that the tasks run again in watch mode when the config changes
