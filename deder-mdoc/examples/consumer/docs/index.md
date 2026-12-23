# Greeter @VERSION@

```scala mdoc
import example.Greeter

Greeter.greet("World")
```

```scala mdoc
site.Examples.names.map(Greeter.greet)
```

Greetings need a name:

```scala mdoc:fail
Greeter.greet()
```
