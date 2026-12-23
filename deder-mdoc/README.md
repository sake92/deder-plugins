# Deder mdoc plugin

Typechecked Markdown documentation with [mdoc](https://scalameta.org/mdoc/): the `scala mdoc` code fences are compiled against a Scala module's classpath and run, and their results are written into the Markdown. Docs that no longer compile fail the build.

```sh
deder exec -t mdoc -m site       # writes .deder/out/site/mdoc/site/ (or the configured output)
deder exec -t mdocCheck -m site  # fails when the committed output is out of date, for CI
```

See [the docs](https://sake92.github.io/deder-plugins/plugins/mdoc.html) and [the consumer example](examples/consumer/deder.pkl).

For local development, `test/smoke.sh` publishes the plugin locally and runs it on a copy of the example.
