# mango4j-spring-logging - Custom Configuration

What happens now?

mango4j-spring-logging allows for custom configuration.

The base configuration allows for the following beans to be overridden or provided:

## LoggerAdapter

In order to customize the logger adapter used, you can create a `@Configuration` class and provide a custom logger adapter to be used.

```java
@Configuration
public class MangoLoggingConfig {

	@Bean
	public LoggerAdapter loggerAdapter() {
		return new CustomLoggerAdapter();
	}

}
```

Where `CustomLoggerAdapter` is a custom implementation of the `LoggerAdapter` interface.

By default, the `MapLoggerAdapter` is used, and a default "string" `DefaultLoggerAdapter` is also available within the library.

## ExceptionLogLevelStrategy

The log level used for an exception is chosen by an `ExceptionLogLevelStrategy`. The default,
`DefaultExceptionLogLevelStrategy`, uses `ERROR` for `RuntimeException`s and `WARN` for other exceptions, `INFO` for
common request validation failures, honours `@LoggableLevel` on the exception class, and uses `ERROR` when
`forceErrorOnException` is set on the method. Provide your own bean to change that:

```java
@Configuration
public class MangoLoggingConfig {

	@Bean
	@Primary
	public ExceptionLogLevelStrategy exceptionLogLevelStrategy() {
		return (throwable, methodInfo) -> throwable instanceof NotFoundException ? Level.INFO : Level.ERROR;
	}

}
```

!!! note "@Primary"
    `DefaultExceptionLogLevelStrategy` is always registered, so a bean of your own needs `@Primary` to be the one used.
    To keep most of the defaults, extend `DefaultExceptionLogLevelStrategy` and override `getLogLevel(Throwable)`.

## ExceptionDetailStrategy

What is logged about an exception (the class, the message, the stack trace, the cause chain, and so on) can be set for the
whole application with an `ExceptionDetailStrategy` bean. There is none by default, so each method's
`logException` applies.

```java
@Configuration
public class MangoLoggingConfig {

	@Bean
	public ExceptionDetailStrategy exceptionDetailStrategy() {
		return ExceptionDetailRules.builder()
			.on(NotFoundException.class)                          // log nothing
			.on(ValidationException.class, CLASS_NAME)
			.build();
	}

}
```

See [exception logging](exception-logging.md#global-rules) for how the rules combine with `@OnException` and
`logException`.

## Aspect ordering

`AspectLogger`, the aspect behind `@LoggableMethod`, is ordered at `Ordered.HIGHEST_PRECEDENCE`
(`Integer.MIN_VALUE`, exposed as `AspectLogger.ORDER`). A lower number runs first and wraps the ones after it, so the
logging aspect is outermost: one log entry covers the whole call, including the other aspects, and it still sees an
exception they throw.

To place one of your own aspects relative to it, use the constant. `@Order` and the `Ordered` interface are
equivalent, so use whichever suits the class:

```java
@Aspect
@Component
@Order(AspectLogger.ORDER + 1)          // runs just inside the logging aspect
public class AuditAspect { ... }
```

```java
@Aspect
@Component
public class AuditAspect implements Ordered {
    @Override
    public int getOrder() {
        return AspectLogger.ORDER + 1;
    }
}
```

An aspect with no order runs last, inside everything else. If a class has both, `Ordered.getOrder()` is used and
`@Order` is ignored. [FlowSink's](../flowsink/flowsink.md#ordering) `FlowAspect` sits at `HIGHEST_PRECEDENCE + 1`, directly inside
the logging aspect when both are present.
