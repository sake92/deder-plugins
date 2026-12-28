# deder-play

Deder plugin for [Play Framework](https://www.playframework.com/) apps. It compiles `conf/routes` to Scala code before every compile, and puts the files of `public/` on the classpath. Use it with [deder-twirl](../deder-twirl) for the templates.

See the [docs](https://sake92.github.io/deder-plugins/plugins/play.html) for setup and configuration.

## Local testing

```sh
deder exec -t publishLocal -m deder-play
deder exec -t publishLocal -m deder-twirl
deder exec -t publishLocal -m deder-packager
cd deder-play/examples/consumer
deder exec -t test -m example-test
deder exec -t run -m example --watch # http://localhost:9000
```

The example uses the `0.9.1-SNAPSHOT` versions of the plugins; change them in its `deder.pkl` if `deder exec -t version` prints another one.
