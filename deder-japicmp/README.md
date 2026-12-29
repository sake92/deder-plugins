# deder-japicmp

Deder plugin for [japicmp](https://siom79.github.io/japicmp/). It compares the API of Java and Scala modules with a published version and writes HTML, Markdown, XML and text reports.

See the [docs](https://sake92.github.io/deder-plugins/plugins/japicmp.html) for setup and configuration.

## Local testing

```sh
deder exec -t publishLocal -m deder-japicmp
cd deder-japicmp/examples/consumer
LIB_VERSION=0.1.0 deder exec -t publishLocal -m lib
# change src/example/Greeter.java, e.g. rename a method
deder exec -t japicmp -m lib
```
