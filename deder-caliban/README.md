# deder-caliban

Deder plugin for [Caliban](https://ghostdogpr.github.io/caliban/) code generation. It generates Caliban clients, or Scala types for Caliban servers, from the module's GraphQL schemas before every compile, and caches the result.

See the [docs](https://sake92.github.io/deder-plugins/plugins/caliban.html) for setup and configuration.

## Local testing

```sh
deder exec -t publishLocal -m deder-caliban
cd deder-caliban/examples/consumer
deder exec -t run -m example
```
