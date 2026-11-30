# mango4j-spring-logging

## Overview

Mango4j Spring logging is a structured logging framework for building robust logging for your Spring Boot applications.

## How to use?

### Add the dependency
In order to make use of the library, you need to import the following dependency into your project.

#### Gradle Dependency

```groovy
implementation("ie.bitstep.mango:mango4j-spring-logging:0.99.3-SNAPSHOT")
```

#### Maven Dependency

```xml
<dependency>
    <groupId>ie.bitstep.mango</groupId>
    <artifactId>mango4j-spring-logging</artifactId>
    <version>0.99.3-SNAPSHOT</version>
</dependency>
```

## What next?

* [Core annotations](annotations-core.md): `@LoggableMethod`, `@LoggableParam`, `@LoggableClass`, `@LoggableField`, masking
  and views
* [Log projections](log-projections.md): logging a class you cannot annotate
* [Exception logging](exception-logging.md): choosing what is logged when a method throws,
  and the structure of the output
* [Custom configuration](custom-config.md): the beans you can provide or override
* [Web context populators](webcontext-populators.md)

Happy coding!
