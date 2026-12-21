# Deder Packager plugin

Packages Java and Scala applications as a directory, zip or tar.gz with `bin/` launcher scripts and `lib/` JARs, like sbt-native-packager's universal format.

```sh
deder exec -t universalZip -m app
```

See [the docs](https://sake92.github.io/deder-plugins/plugins/packager.html) and [the consumer example](examples/consumer/deder.pkl). It needs a Deder server newer than 0.25.0 (early access).

For local development, `test/smoke.sh` publishes the plugin locally, packages the example and runs the unpacked launchers.
