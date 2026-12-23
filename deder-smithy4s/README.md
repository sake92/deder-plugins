# deder-smithy4s

Deder plugin for [Smithy4s](https://disneystreaming.github.io/smithy4s/). It generates Scala code, OpenAPI specs and Smithy library resources from the module's Smithy models before every compile, and caches the result.

See the [docs](https://sake92.github.io/deder-plugins/plugins/smithy4s.html) for setup and configuration.

## Local testing

```sh
deder exec -t publishLocal -m deder-smithy4s
cd deder-smithy4s/examples/consumer
deder exec -t run -m example
```
