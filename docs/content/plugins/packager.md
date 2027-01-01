---
title: Packager
description: Package applications as zip, tar.gz, .deb, container images and native installers (jpackage)
pagination:
  enabled: false
layout: page.html
---

# Packager

Packages a Java or Scala application as a directory, zip, tar.gz, `.deb` or container image, with launcher scripts, or as a native installer made by [jpackage](#native-installers-jpackage), like the universal format of [sbt-native-packager](https://www.scala-sbt.org/sbt-native-packager/formats/universal.html):

```
greeter-1.0.0/
  bin/greeter        # POSIX shell launcher
  bin/greeter.bat    # Windows launcher
  lib/app.jar        # the module, then the modules it depends on
  lib/core.jar
  lib/os-lib_3-0.11.4.jar
  conf/app.conf      # extra files from `mappings`
```

Needs Deder 0.29.0 or newer.

Add the plugin's package to your project's `PklProject`, next to Deder's (see [Pkl packages](https://sake92.github.io/deder/reference/pkl-project.html)):

```pkl
dependencies {
  ["deder"] { uri = "package://sake92.github.io/deder/pkl/config@0.29.0" }
  ["packager"] { uri = "package://sake92.github.io/deder-plugins/pkl/packager@0.10.0" }
}
```

```pkl
import "@packager/PackagerPlugin.pkl" as Packager

plugins {
  new Packager.PackagerPlugin {
    config {
      modules {
        ["app"] {
          name = "greeter"
          jvmOptions { "-Xmx512m" }
          mappings { ["conf/app.conf"] = "conf/app.conf" }
        }
      }
    }
  }
}
```

```sh
deder exec -t universalZip -m app   # .deder/out/app/universalZip/greeter-1.0.0.zip
deder exec -t universalTgz -m app   # .deder/out/app/universalTgz/greeter-1.0.0.tgz
deder exec -t universalStage -m app # just the directory, .deder/out/app/universalStage/greeter-1.0.0
```

The archives contain one top-level directory, `<name>-<version>`, and keep the launchers executable. Unpack one and run `bin/greeter`; arguments are passed to the application.

## Launchers

- `bin/<name>` is a POSIX `sh` script. It finds the package directory (following symlinks, so you can link it from a directory on `PATH`), uses `$JAVA_HOME/bin/java` if `JAVA_HOME` is set and `java` otherwise, and runs the main class with the JARs of `lib/` in classpath order.
- `bin/<name>.bat` does the same on Windows. It writes the classpath to an argument file in `%TEMP%`, one entry per line, and runs `java @<file>`, which stays under cmd.exe's command length limit and keeps the classpath order. It deletes the file when Java exits. Argument files need Java 9 or newer.

Both launchers handle these arguments, like sbt-native-packager's, and pass everything else to the application:

| Argument | Meaning |
|----------|---------|
| `-J<option>` | JVM option, e.g. `-J-Xmx2g` |
| `-D<name>=<value>` | System property. On Windows, quote it: `"-Dname=value"` (cmd.exe splits at `=`). |
| `-jvm-debug <port>` | Lets a debugger attach on the port |
| `-java-home <path>` | The Java installation to use |
| `-v`, `-verbose` | Print the `java` command before running it |
| `-h`, `--help` | Print the usage |
| `--` | Everything after it goes to the application, even arguments that look like the ones above |

`conf/application.ini`, if the package has one (add it with `mappings`), holds default arguments, one per line, read as if they came first on the command line. Lines starting with `#` are comments:

```
# conf/application.ini
-J-Xmx1g
-Dconfig.file=conf/app.conf
```

Java is the one given with `-java-home`, else the bundled runtime in `jre/` (see jlink below), else `$JAVA_HOME/bin/java`, else `java`. JVM options come in this order, so later ones win: the configured `jvmOptions`, the `JAVA_OPTS` environment variable, the application's own variable (`<NAME>_OPTS`, e.g. `GREETER_OPTS`), `conf/application.ini`, the command line.

## Classpath

Like sbt-pack, and unlike an assembly (fat JAR), the package keeps every JAR as it is in `lib/`: nothing is merged, so there are no conflicting `META-INF/services` files, `reference.conf` files or signatures to resolve. The classpath is, in order:

1. the `extraClasspath` paths, e.g. `conf`,
2. the JAR of the module, then those of the modules it depends on,
3. the dependency JARs, in the order of the module's runtime classpath (coursier has already picked one version of each library).

The launchers list the JARs one by one, never as a `lib/*` wildcard, whose order is up to the JVM.

`extraClasspath` puts directories of the package first, so files there win over the same resources in the JARs and can be edited after installing, e.g. a `logback.xml` or an `application.conf`. Add the files with `mappings`; the paths must be in the package. `"dir/*"` adds the JARs of a directory.

```pkl
mappings { ["conf/logback.xml"] = "conf/logback.xml" }
extraClasspath { "conf" }
```

JARs keep their file names in `lib/`. When two have the same name (the same artifact and version from two groups), both get the names of the directories above them, from the group in the coursier cache: `org.typelevel-cats-core-2.0.jar`.

To see the exact classpath, run a launcher with `-v`. The Windows launcher also prints its argument file.

## More launchers

`extraLaunchers` adds launchers for other main classes, with the same classpath and options, e.g. `extraLaunchers { ["greeter-admin"] = "example.Admin" }` adds `bin/greeter-admin`. `launcherEnv` sets environment variables in all launchers, unless they are set already, e.g. `launcherEnv { ["APP_ENV"] = "production" }`.

## Configuration

Set fields in `defaults`, for all modules, or in `modules { ["module-id"] { ... } }`, for one. A module's entry starts from `defaults` and changes only what it sets. `jvmOptions { ... }` and `mappings { ... }` add to the values of `defaults` (or the field's default below); to replace them, write the type: `jvmOptions = new Listing { ... }`, `mappings = new Mapping { ... }`.

| Field | Default | Purpose |
|-------|---------|---------|
| `name` | module id | Name of the launchers and of the package. |
| `version` | version of the module's `pomSettings`, if any | Version in the package name. Without one the package is just `<name>`. |
| `mainClass` | the module's main class | Main class the launchers run. |
| `jvmOptions` | `{}` | JVM options the launchers pass to `java`, before `JAVA_OPTS`. |
| `mappings` | `{}` | Extra files and directories: path relative to the module root, to path in the package. Files get the usual permissions there, so everyone can read them: the plugin warns about private ones (e.g. mode `600`). |
| `extraClasspath` | `{}` | Paths in the package on the classpath before the JARs, e.g. `"conf"`. See [Classpath](#classpath). |
| `extraLaunchers` | `{}` | More launchers: name to main class. |
| `launcherEnv` | `{}` | Environment variables the launchers set when not set already. |
| `jlink` | `false` | Bundle a Java runtime in `jre/`, see below. |
| `jlinkModules` | `{}` | Modules to add to the runtime besides those `jdeps` finds. |
| `jlinkOptions` | `--strip-java-debug-attributes`, `--no-header-files`, `--no-man-pages`, `--compress=zip-6` | Options for `jlink`. Use `--compress=2` instead on JDKs older than 21. Avoid `--strip-debug` on Linux unless binutils is installed: there it also strips native symbols with `objcopy`. |

## Bundled Java runtime (jlink)

With `jlink = true`, the package gets a Java runtime in `jre/` with only the modules the application needs, so it runs where no Java is installed. The launchers use it before `JAVA_HOME`. A small application gets a runtime of about 30 MB instead of a full JRE.

- The modules are found by running `jdeps` on all the JARs. Modules loaded only by reflection or through `ServiceLoader` (e.g. `java.naming` for JNDI, `jdk.crypto.ec` for some TLS setups on older JDKs) can't be found that way: add them to `jlinkModules`.
- The runtime is made from the module's `javaHome`, or the JDK running Deder, which must be a JDK (it needs `jdeps`, `jlink` and the `jmods`).
- It runs only on the OS and architecture of that JDK: a package made on macOS has a macOS runtime. Container images leave `jre/` out and use the base image's Java.
- The runtime is made again only when the JARs, the modules, the options or the JDK change (`universalJlink` task).

## Debian packages

`deder exec -t debianPackage -m app` builds `.deder/out/app/debianPackage/<name>_<version>_all.deb`, without needing `dpkg`. It needs `debianMaintainer` and a version (from `version` or the module's `pomSettings`).

```pkl
["app"] {
  name = "greeter"
  debianMaintainer = "Jane Doe <jane@example.com>"
  debianSummary = "Greets people"
  serverApp = true
}
```

The package installs:

- the staged application in `/usr/share/<name>`, with a link in `/usr/bin` for each launcher (the `.bat` launchers are left out),
- its `conf/` directory in `/etc/<name>`, linked from `/usr/share/<name>/conf`. Files in `/etc` are conffiles: `dpkg` keeps your changes to them on upgrade.

In the package version, the `-` before a pre-release part is a `~`: `1.0.0-SNAPSHOT` becomes `1.0.0~SNAPSHOT`. `dpkg` sorts that before `1.0.0`, so the release upgrades it.

It depends on `java17-runtime-headless`, which OpenJDK 17 and every newer OpenJDK package provide; set `debianDepends` for something else. A bundled runtime (`jlink`) is included only when the package is built on Linux: the package is then for that architecture and depends on no Java. Built elsewhere, the runtime is left out with a warning.

### Server applications

With `serverApp = true`, the application is installed as a systemd service, like sbt-native-packager's Java server archetype:

- a system user and group (`serverUser`, default the package name), created on install if they do not exist,
- `/usr/lib/systemd/system/<name>.service`, which runs the launcher as that user in `/usr/share/<name>`, restarts it on failure and reads its environment from `/etc/default/<name>` (a conffile, e.g. for `JAVA_OPTS`),
- `/var/log/<name>`, owned by the user and linked from `/usr/share/<name>/logs`.

On install the service is enabled, and started when systemd is running (not in most containers). An upgrade restarts it, but keeps a service disabled that you disabled with `systemctl disable`. On removal it is stopped. Purging the package also deletes the log directory. The user and the group stay, as other packages or files may use them; delete them with `userdel` if you don't need them.

| Field | Default | Purpose |
|-------|---------|---------|
| `debianMaintainer` | none | Package maintainer, e.g. `"Jane Doe <jane@example.com>"`. Needed. |
| `debianSummary` | the package name | One-line description. |
| `debianDescription` | none | Longer description; blank lines separate paragraphs. |
| `debianDepends` | `java17-runtime-headless`, or none with a bundled runtime | Packages it depends on. |
| `debianSection` | `"java"` | Package section. |
| `serverApp` | `false` | Install as a systemd service. |
| `serverUser` | the package name | User and group the service runs as. |

## Tasks

| Task | What it does |
|------|--------------|
| `packagerConfig` | A hash of the module's merged config. It exists so that the tasks run again in watch mode when the config changes. |
| `universalModuleJars` | JARs of the module and of the modules it depends on. |
| `universalJlink` | Makes the bundled Java runtime, when `jlink` is on. |
| `universalStage` | Lays out the package directory. |
| `universalZip` | Packages the staged directory as a zip. |
| `universalTgz` | Packages the staged directory as a tar.gz. |
| `debianPackage` | Packages the staged directory as a `.deb`, see above. |
| `jpackage` | Makes an app image or a native installer with `jpackage`, see below. |
| `dockerImageTar` | Builds a container image into `.deder/out/<module>/dockerImageTar/image.tar`, for `docker load -i`. |
| `dockerImageBuild` | Builds a container image into the local Docker daemon. |
| `dockerImagePush` | Builds a container image and pushes it to its registry. |

All of them exist for Java and Scala (JVM) modules.

## Native installers (jpackage)

`deder exec -t jpackage -m app` runs the JDK's [`jpackage`](https://docs.oracle.com/en/java/javase/21/jpackage/) and returns what it made in `.deder/out/app/jpackage/dist/`: an app image (a directory with a native launcher and a Java runtime, `greeter.app` on macOS) or an installer. jpackage makes them only for the OS it runs on, so build each one on its own OS, e.g. in a CI matrix. The same config serves them all:

```pkl
["cli"] {
  name = "flatmark"
  jpackageTypes { ["linux"] = "deb"; ["macos"] = "pkg"; ["windows"] = "msi" }
  jpackageOsOptions {
    ["linux"] { "--resource-dir"; "resources/jpackage/ubuntu"; "--linux-deb-maintainer"; "jane@example.com" }
    ["macos"] { "--app-version"; "1.0.0"; "--mac-package-identifier"; "com.example.flatmark" }
    ["windows"] { "--win-console"; "--win-dir-chooser"; "--win-upgrade-uuid"; "1e8c20e9-f7d8-45da-ba93-22110813ad93" }
  }
}
```

- The input is the module's JARs and the runtime classpath's JARs, numbered (`001-app.jar`, ...) to keep the classpath order. `jvmOptions` become `--java-options` (`$APPDIR` is the JAR directory), `extraLaunchers` become more launchers (`--add-launcher`).
- The runtime is the bundled one when `jlink` is on (`--runtime-image`), else jpackage makes one with its default modules.
- The app version is `jpackageAppVersion`, else the numeric start of the version (`1.2.3` of `1.2.3-SNAPSHOT`). macOS needs a first number of 1 or more, and Windows installers have their own limits: when the version does not fit, set it for that OS in `jpackageOsOptions` (`--app-version` there wins).
- Options run from the module root, so relative paths like `--resource-dir` start there. They win over the app version and the runtime image the plugin passes.
- `mappings`, `extraClasspath`, `launcherEnv` and `bin/` scripts don't apply. Add files with `--app-content` (JDK 18 or newer).
- Installers need the OS's tools: `dpkg-deb` and `fakeroot` for `deb`, `rpmbuild` for `rpm`, the WiX toolset for `exe` and `msi`.

| Field | Default | Purpose |
|-------|---------|---------|
| `jpackageTypes` | `{}` | What to make on each OS (`linux`, `macos`, `windows`): `app-image`, `deb`, `rpm`, `dmg`, `pkg`, `exe` or `msi`. An OS not listed gets an `app-image`. |
| `jpackageAppVersion` | numeric start of the version | Installer version, numbers and dots only. |
| `jpackageOptions` | `{}` | More `jpackage` options on every OS, e.g. `"--vendor"; "Acme"`. |
| `jpackageOsOptions` | `{}` | More `jpackage` options on one OS, after `jpackageOptions`. |

## Container images

The `docker*` tasks build an image with [Jib](https://github.com/GoogleContainerTools/jib): no Dockerfile, and no Docker daemon, except for `dockerImageBuild`, which loads the image into one.

```sh
deder exec -t dockerImageTar -m app && docker load -i .deder/out/app/dockerImageTar/image.tar
deder exec -t dockerImageBuild -m app
deder exec -t dockerImagePush -m app
docker run --rm greeter:1.0.0
```

The image is the base image plus the staged package in `/opt/<name>`, which is also the working directory, without the bundled `jre/`. What it runs depends on `dockerEntrypoint`:

- `"launcher"` (the default) runs `/opt/<name>/bin/<name>`, so `docker run` arguments go to the launcher: `-D`, `-J` and `-jvm-debug` work, and `conf/application.ini` is read. The base image needs a JRE and `/bin/sh` (the default, `eclipse-temurin:21-jre`, has both).
- `"java"` runs `java @/opt/<name>/java.args` from the base image's `PATH`, so it works on images without a shell, like `gcr.io/distroless/java21-debian12`. The argument file holds the configured `jvmOptions`, the launcher's classpath (one entry per line) and the main class: `docker run --rm --entrypoint cat <image> /opt/<name>/java.args` shows them, on images that have `cat`. Launcher arguments and `conf/application.ini` don't apply; set JVM options with the `JAVA_TOOL_OPTIONS` environment variable.

`dockerCmd` gives default arguments, used when `docker run` gets none.

The package is split into three layers, so a rebuild only replaces what changed: the dependency JARs, the JARs of the module and the modules it depends on, then the launchers and extra files.

The image is tagged `<repository>:<tag>` for every tag. Pushing (and pulling a private base image) uses the credentials of `docker login`, from the Docker config and its credential helpers.

| Field | Default | Purpose |
|-------|---------|---------|
| `dockerBaseImage` | `"eclipse-temurin:21-jre"` | Image to build on. Needs a JRE, and `/bin/sh` for the launcher entrypoint. |
| `dockerEntrypoint` | `"launcher"` | `"launcher"` or `"java"`, see above. |
| `dockerCmd` | `{}` | Default arguments of the application. |
| `dockerRepository` | the package name | Image repository, e.g. `"ghcr.io/me/greeter"`. |
| `dockerTags` | the version, if any, and `"latest"` | Image tags. |
| `dockerPlatforms` | `{ "linux/amd64" }` | `<os>/<architecture>` of the image, e.g. `"linux/arm64"`. Several make a multi-platform image, which can only be pushed (`dockerImagePush`). The base image must exist for each. |
| `dockerVolumes` | `{}` | Directories that are volumes, e.g. `"/opt/greeter/data"`. |
| `dockerPorts` | `{}` | TCP ports the image exposes. |
| `dockerEnv` | `{}` | Environment variables. |
| `dockerLabels` | `{}` | Labels. |
| `dockerUser` | the base image's | User to run as, e.g. `"1000:1000"`. |
| `dockerAllowInsecureRegistries` | `false` | Allow registries without HTTPS, e.g. a local test registry. |
