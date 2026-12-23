# deder-twirl

Deder plugin for [Twirl](https://github.com/playframework/twirl) templates. It compiles the module's `*.scala.html` (and `.txt`, `.xml`, `.js`) templates to Scala code before every compile, and caches the result.

See the [docs](https://sake92.github.io/deder-plugins/plugins/twirl.html) for setup and configuration.

## Local testing

```sh
deder exec -t publishLocal -m deder-twirl
cd deder-twirl/examples/consumer
deder exec -t run -m example
```
