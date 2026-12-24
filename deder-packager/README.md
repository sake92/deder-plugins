# Deder Packager plugin

Packages Java and Scala applications as a directory, zip, tar.gz, `.deb` (optionally a systemd service), container image (built with Jib, no Docker daemon needed) or native installer (jpackage), with `bin/` launcher scripts and `lib/` JARs, like sbt-native-packager.

```sh
deder exec -t universalZip -m app
```

See [the docs](https://sake92.github.io/deder-plugins/plugins/packager.html) and [the consumer example](examples/consumer/deder.pkl). It needs Deder 0.26.0 or newer.

For local development, `test/smoke.sh` publishes the plugin locally, packages the example and runs the unpacked launchers.
