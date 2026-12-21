# Deder Scoverage plugin

Measures statement and branch coverage of Scala 2 and Scala 3 modules with [scoverage](https://github.com/scoverage), without touching the normal build: the sources are compiled a second time, with instrumentation, into the plugin's own directory, and the tests run against those classes.

```sh
deder exec -t scoverageReport -m core-test
```

See [the docs](https://sake92.github.io/deder-plugins/plugins/scoverage.html) and [the consumer example](examples/consumer/deder.pkl). It needs a Deder server newer than 0.25.0 (early access).

For local development, `test/smoke.sh` publishes the plugin locally and runs it on a copy of the example.
