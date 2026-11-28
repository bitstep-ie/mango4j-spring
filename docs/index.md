# mango4j-spring

Spring Boot support libraries. They build on the plain-Java [mango4j](https://github.com/bitstep-ie/mango4j)
modules and share its version.

Code repository [*is available here*](https://github.com/bitstep-ie/mango4j-spring).

## Modules

| Artifact | Purpose |
|---|---|
| `mango4j-spring-aop` | Spring AOP support classes, see [aop](mango4j-spring/mango4j-spring-aop.md) |
| `mango4j-spring-logging` | Annotation-based logging, see [logging](mango4j-spring/mango4j-spring-logging.md) |
| `mango4j-spring-data` | Spring Data helpers such as `OffsetLimitPageable`, see [data](mango4j-spring/mango4j-spring-data.md) |
| `mango4j-spring-flowsink` | FlowSink integration for Spring, see [flowsink](mango4j-spring/mango4j-spring-flowsink.md) |
| `mango4j-spring-flowsink-boot` | Spring Boot auto-configuration for FlowSink |
| `mango4j-spring-swarm` | PostgreSQL-backed distributed task executor, see [swarm](mango4j-spring/mango4j-spring-swarm.md) |

## Requirements

| | Version |
|---|---|
| JDK | 25 |
| Maven | 3.9 or later |
| Spring Boot | 4.1 |

The supported versions are also listed in [version compatibility](mango4j-spring/version-compatibility.md).

## Component detection

In order for the `mango4j-spring` components (beans) to be picked up, please make sure to include `"ie.bitstep.mango.spring"` in your `ComponentScan`.

```java
@ComponentScan(basePackages = {"ie.bitstep.mango.spring"})
```
