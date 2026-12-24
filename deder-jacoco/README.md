# Deder JaCoCo plugin

Measures line, branch and instruction coverage of Java and Scala modules with [JaCoCo](https://www.jacoco.org/jacoco/): the tests run with the JaCoCo agent, and nothing is compiled a second time.

```sh
deder exec -t jacocoReport -m calc-test
```

See [the docs](https://sake92.github.io/deder-plugins/plugins/jacoco.html) and [the consumer example](examples/consumer/deder.pkl). It needs Deder 0.26.0 or newer.

For local development, `test/smoke.sh` publishes the plugin locally and runs it on a copy of the example.
