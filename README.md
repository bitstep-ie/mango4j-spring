# mango4j-spring

[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=bitstep-ie_mango4j-spring&metric=security_rating)](https://sonarcloud.io/summary/new_code?id=bitstep-ie_mango4j-spring)
[![Code Smells](https://sonarcloud.io/api/project_badges/measure?project=bitstep-ie_mango4j-spring&metric=code_smells)](https://sonarcloud.io/summary/new_code?id=bitstep-ie_mango4j-spring)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=bitstep-ie_mango4j-spring&metric=coverage)](https://sonarcloud.io/summary/new_code?id=bitstep-ie_mango4j-spring)
[![Vulnerabilities](https://sonarcloud.io/api/project_badges/measure?project=bitstep-ie_mango4j-spring&metric=vulnerabilities)](https://sonarcloud.io/summary/new_code?id=bitstep-ie_mango4j-spring)

[![CI](https://github.com/bitstep-ie/mango4j-spring/actions/workflows/ci.yml/badge.svg)](https://github.com/bitstep-ie/mango4j-spring/actions/workflows/ci.yml)
[![CodeQL](https://github.com/bitstep-ie/mango4j-spring/actions/workflows/codeql.yml/badge.svg)](https://github.com/bitstep-ie/mango4j-spring/actions/workflows/codeql.yml)
[![Dependabot](https://github.com/bitstep-ie/mango4j-spring/actions/workflows/dependabot/dependabot-updates/badge.svg)](https://github.com/bitstep-ie/mango4j-spring/actions/workflows/dependabot/dependabot-updates)
[![Maven Central](https://img.shields.io/maven-central/v/ie.bitstep.mango/mango4j-spring-logging)](https://central.sonatype.com/namespace/ie.bitstep.mango)

<br />
<div align="center">
    <a href="https://github.com/bitstep-ie/mango4j-spring">
    <picture>
        <source srcset="documentation/docs/assets/mango-with-text-black.png" media="(prefers-color-scheme: light)">
        <source srcset="documentation/docs/assets/mango-with-text-white.png" media="(prefers-color-scheme: dark)">
        <img src="documentation/docs/assets/mango-with-text-black.png" alt="mango Logo">
    </picture>
    </a>
    <h3 align="center">mango4j-spring</h3>
    <p align="center">
        Spring Boot support libraries for mango4j
        <br />
        <a href="https://bitstep-ie.github.io/mango4j-spring/latest/"><strong>📚 Explore the docs »</strong></a>
        <br />
        <br />
        <a href="https://github.com/bitstep-ie/mango4j-spring/issues/new?template=bug_report.md">
            🐛 Report Bug
        </a>
        &middot;
        <a href="https://github.com/bitstep-ie/mango4j-spring/issues/new?template=feature_request.md">
            💡 Request Feature
        </a>
    </p>
</div>
<br />

Spring Boot support libraries, built on the plain-Java [mango4j](https://github.com/bitstep-ie/mango4j)
modules. Everything here shares one version (currently `0.99.3-SNAPSHOT`), and you depend only on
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
    <version>0.99.3-SNAPSHOT</version>
</dependency>
```

See the [documentation site](https://bitstep-ie.github.io/mango4j-spring/latest/) for each module (sources in [documentation/docs](documentation/docs/index.md)).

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
