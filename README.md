# mango4j-spring

Spring Boot support libraries, built on the plain-Java [mango4j](https://github.com/bitstep-ie/mango4j)
modules. Everything here shares one version (currently `0.99.0-SNAPSHOT`), and you depend only on
the artifacts you need.

Group ID: `ie.bitstep.mango`

## Modules

| Artifact | What it is for |
|---|---|
| `mango4j-spring-aop` | Spring AOP support classes shared by the other modules |
| `mango4j-spring-data` | Spring Data helpers such as `OffsetLimitPageable` |

Naming rule across both repositories: `mango4j-*` is plain Java, `mango4j-spring-*` needs Spring.

## Using the libraries

```xml
<dependency>
    <groupId>ie.bitstep.mango</groupId>
    <artifactId>mango4j-spring-logging</artifactId>
    <version>0.99.0-SNAPSHOT</version>
</dependency>
```

See the [documentation](documentation/docs/index.md) for each module.

## Contributions

All contributions are welcome. Please read [contributing.md](contributing.md) first.

## Development

### Prerequisites

- JDK 25
- Maven 3.9 or later
- Git

### Build

This repository depends on `mango4j` (the parent pom), so
build and install that first, then run from this directory:

```bash
mvn clean install
mvn -pl mango4j-spring-logging -am clean verify   # one module and what it needs here
```

Mutation testing with the project's thresholds: `mvn clean verify -Phammer-time`.
Publishing to Maven Central uses the `release` profile (GPG signing): `mvn deploy -Prelease`.

## Repository layout

```
mango4j-spring/
  pom.xml                  reactor: builds everything
  mango4j-spring-parent/   Spring-specific config (Boot BOM), inherits from mango4j-parent
  mango4j-spring-<module>/ the modules
  documentation/           the MkDocs site (docs/ holds the pages)
```

## Licence

Apache License 2.0, see [LICENSE](LICENSE).
