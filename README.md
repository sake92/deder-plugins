# deder-plugins

Official plugins for the [Deder build tool](https://sake92.github.io/deder/).

See the [docs website](https://sake92.github.io/deder-plugins/) for setup and usage.

## Plugins

| Plugin | Description | Source |
|--------|-------------|--------|
| [Build Info](https://sake92.github.io/deder-plugins/plugins/build-info.html) | Generates a Scala object, a Java class or a `.properties` file with build metadata. | [deder-build-info](deder-build-info) |
| [Spring Boot](https://sake92.github.io/deder-plugins/plugins/spring-boot.html) | Bundles and runs Spring Boot applications. | [deder-spring-boot](deder-spring-boot) |
| [Protobuf](https://sake92.github.io/deder-plugins/plugins/protobuf.html) | Generates protobuf and gRPC code from `.proto` files. | [deder-protobuf](deder-protobuf) |
| [Flyway](https://sake92.github.io/deder-plugins/plugins/flyway.html) | Runs SQL database migrations. | [deder-flyway](deder-flyway) |
| [JMH](https://sake92.github.io/deder-plugins/plugins/jmh.html) | Runs Java and Scala microbenchmarks. | [deder-jmh](deder-jmh) |
| [OWASP Dependency-Check](https://sake92.github.io/deder-plugins/plugins/owasp-dependency-check.html) | Scans runtime dependencies for known vulnerabilities. | [deder-owasp-dependency-check](deder-owasp-dependency-check) |
| [MiMa](https://sake92.github.io/deder-plugins/plugins/mima.html) | Checks binary compatibility against previous releases. | [deder-mima](deder-mima) |
| [japicmp](https://sake92.github.io/deder-plugins/plugins/japicmp.html) | Reports API changes since a published version. | [deder-japicmp](deder-japicmp) |
| [Sourcegen](https://sake92.github.io/deder-plugins/plugins/sourcegen.html) | Generates source code from user-written Scala scripts. | [deder-sourcegen](deder-sourcegen) |
| [OpenAPI4s](https://sake92.github.io/deder-plugins/plugins/openapi4s.html) | Generates editable Scala sources from OpenAPI or JSON Schema. | [deder-openapi4s](deder-openapi4s) |
| [Pkl](https://sake92.github.io/deder-plugins/plugins/pkl.html) | Generates Java classes from Pkl modules. | [deder-pkl](deder-pkl) |
| [Squery](https://sake92.github.io/deder-plugins/plugins/squery.html) | Generates Scala row models and DAOs from a JDBC database. | [deder-squery](deder-squery) |
| [Packager](https://sake92.github.io/deder-plugins/plugins/packager.html) | Packages applications as zip, tar.gz, .deb and container images with launcher scripts, or native installers with jpackage. | [deder-packager](deder-packager) |
| [JaCoCo](https://sake92.github.io/deder-plugins/plugins/jacoco.html) | Measures line, branch and instruction coverage of Java and Scala code. | [deder-jacoco](deder-jacoco) |
| [Scoverage](https://sake92.github.io/deder-plugins/plugins/scoverage.html) | Measures statement and branch coverage of Scala code. | [deder-scoverage](deder-scoverage) |
| [Microbench](https://sake92.github.io/deder-plugins/plugins/microbench.html) | Runs benchmarks on the JVM, Scala Native and Scala.js. | [deder-microbench](deder-microbench) |
| [Header](https://sake92.github.io/deder-plugins/plugins/header.html) | Creates and checks license headers in source files. | [deder-header](deder-header) |
| [Java Format](https://sake92.github.io/deder-plugins/plugins/java-format.html) | Formats Java source files and sorts their imports. | [deder-java-format](deder-java-format) |
| [mdoc](https://sake92.github.io/deder-plugins/plugins/mdoc.html) | Compiles and runs the Scala code in Markdown docs. | [deder-mdoc](deder-mdoc) |
| [Smithy4s](https://sake92.github.io/deder-plugins/plugins/smithy4s.html) | Generates Scala code and OpenAPI specs from Smithy models. | [deder-smithy4s](deder-smithy4s) |
| [missinglink](https://sake92.github.io/deder-plugins/plugins/missinglink.html) | Finds calls to classes and methods missing from the runtime classpath. | [deder-missinglink](deder-missinglink) |
| [Twirl](https://sake92.github.io/deder-plugins/plugins/twirl.html) | Compiles Twirl templates (HTML, text, XML, JavaScript) to Scala code. | [deder-twirl](deder-twirl) |
| [Play](https://sake92.github.io/deder-plugins/plugins/play.html) | Compiles Play routes files and adds static assets, to build and run Play apps. | [deder-play](deder-play) |
| [Caliban](https://sake92.github.io/deder-plugins/plugins/caliban.html) | Generates Caliban GraphQL clients and server types from GraphQL schemas. | [deder-caliban](deder-caliban) |
| [Avro](https://sake92.github.io/deder-plugins/plugins/avro.html) | Generates Scala case classes from Avro schemas. | [deder-avro](deder-avro) |
| [Stryker4s](https://sake92.github.io/deder-plugins/plugins/stryker4s.html) | Tests the tests of Scala code with mutation testing. | [deder-stryker4s](deder-stryker4s) |

## License

[Apache License 2.0](LICENSE)
