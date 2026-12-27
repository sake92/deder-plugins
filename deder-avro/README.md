# deder-avro

Deder plugin for [Avro](https://avro.apache.org/). It generates Scala case classes from the module's Avro schemas with [avrohugger](https://github.com/julianpeeters/avrohugger) before every compile, and caches the result.

See the [docs](https://sake92.github.io/deder-plugins/plugins/avro.html) for setup and configuration.

## Local testing

```sh
deder exec -t publishLocal -m deder-avro
cd deder-avro/examples/consumer
deder exec -t run -m example
deder exec -t run -m example-specific
```
