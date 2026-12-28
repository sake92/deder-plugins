# deder-stryker4s

Deder plugin for mutation testing of Scala code with [Stryker4s](https://stryker-mutator.io/docs/stryker4s/getting-started/). It changes the code in small ways and reports the changes that no test notices.

See the [docs](https://sake92.github.io/deder-plugins/plugins/stryker4s.html) for setup and configuration.

## Local testing

```sh
deder exec -t publishLocal -m deder-stryker4s
cd deder-stryker4s/examples/consumer
deder exec -t stryker -m core-test
```

`test/smoke.sh` runs the example's modules and checks the results.
