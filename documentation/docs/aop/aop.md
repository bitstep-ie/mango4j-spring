# mango4j-spring-aop

## Overview

`mango4j-spring-aop` is a small toolkit for writing Spring AOP aspects and advice. It gives you:

* cached **method metadata** for an intercepted call (`MethodInfo`),
* **named, modifiable parameters** for an intercepted call (`ParameterMapper`),
* a way for a bean to reach **its own proxy** from inside the bean (`WithSpringAOP`),
* a fluent builder for creating **proxies by hand** (`ProxyBuilder`).

[mango4j-spring-logging](../logging/logging.md) is built on it. [FlowSink](../flowsink/flowsink.md) enables the same
exposed proxy for its own aspects.

## How to use?

### Add the dependency

```groovy
implementation("ie.bitstep.mango:mango4j-spring-aop:0.99.0-SNAPSHOT")
```

```xml
<dependency>
    <groupId>ie.bitstep.mango</groupId>
    <artifactId>mango4j-spring-aop</artifactId>
    <version>0.99.0-SNAPSHOT</version>
</dependency>
```

!!! note "Spring AOP is not pulled in for you"
    `spring-aop` is a `provided` dependency, so the library works with whatever Spring version your application
    already uses. A Spring Boot application with `spring-boot-starter-aop` (or any starter that brings it in) has it
    already.

## Calling your own proxy: `WithSpringAOP`

Spring AOP applies advice by wrapping a bean in a proxy. A call from one method of a bean to another method of the
same bean (`this.other()`) does not go through the proxy, so the advice never runs. `WithSpringAOP.proxy()` returns the
proxy of the bean currently being invoked, so the second call is intercepted like any other.

```java
@Service
public class OrderService {

    public void placeAll(List<Order> orders) {
        OrderService self = WithSpringAOP.proxy();
        orders.forEach(self::place);          // each call goes through the aspects
    }

    @LoggableMethod
    public void place(Order order) { ... }
}
```

It requires the proxy to be exposed:

```java
@EnableAspectJAutoProxy(exposeProxy = true)
```

`proxy()` throws an `IllegalStateException` when the proxy is not available. That happens when `exposeProxy` is not
`true`, or when it is called on a different thread from the intercepted call.

!!! tip
    [`@EnableMangoFlowSink`](../flowsink/flowsink.md) already enables the auto proxy with `exposeProxy = true`.

## Describing a call: `MethodInfo`

`MethodInfo` describes the method an aspect is intercepting, so aspects do not each re-derive the same things.

```java
@Around("@annotation(Audited)")
public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
    MethodInfo info = MethodInfoFactory.getMethodInfo(joinPoint);

    info.getCanonicalClassName();            // "com.acme.OrderService"
    info.getMethodName();                    // "place"
    info.getSourcePackageName();             // "com.acme"
    info.getSourceSimpleClassName();         // "OrderService"
    info.getLineNumber();                    // 42
    info.toString();                         // "OrderService.place"
    info.logger().info("entering {}", info); // logger of the target class
    Audited audited = info.getDeclaredAnnotation(Audited.class);

    return joinPoint.proceed();
}
```

| Member | Description |
|---|---|
| `getMethod()`, `getTargetClass()` | The reflected method and the class of the target bean. |
| `getCanonicalClassName()`, `getSimpleClassName()`, `getMethodName()` | Names of the target class and method. |
| `getSourcePackageName()`, `getSourceSimpleClassName()`, `getSourceClassName()` | The package, the class without its package, and the fully qualified name of the class that **declares** the code that runs. Unlike the target class this is the superclass for an inherited method, and the implementation for a call made through an interface. A nested class is written `Outer$Inner`. The package is empty for the default package. |
| `getLineNumber()` | The first line of the method, read from the line numbers the compiler recorded in the class file. `null` when the class was compiled without line numbers (`-g:none`) or its bytes cannot be read. |
| `getDeclaredAnnotation(Class)` / `hasDeclaredAnnotation(Class)` | Looks the annotation up with Spring's `AnnotationUtils.findAnnotation`, so annotations on interfaces, superclasses and meta-annotations are found. |
| `getAnnotations()`, `getParameterAnnotations()` | The method's annotations and its parameters' annotations. |
| `logger()` | An SLF4J logger for the target class. |

The source members are worked out the first time one is asked for and then cached, so they cost nothing if you never
call them. The [logging module](../logging/annotations-core.md#the-source-node) uses them for the `source` node of every
log entry.

You can also build one directly, from a join point (`new MethodInfo(joinPoint)`) or from a class and a method
(`new MethodInfo(targetClass, method)`), which is handy in tests.

`MethodInfoFactory` caches one `MethodInfo` per target class and method, so building them per call is cheap.
`MethodInfo` also serialises cleanly to JSON, as `{"class": "...", "name": "..."}`.

`ThrowableInfo` pairs a `Throwable` with the `MethodInfo` of the method that threw it, for aspects that pass failures on
to other components.

## Reading and changing arguments: `ParameterMapper`

`ParameterMapper.map(joinPoint)` pairs each argument with its declared `Parameter`, so an aspect can work by name and
annotation instead of by index. Changing an argument takes two steps: call `setValue` on its `ParameterValue`, then
hand `getModifiedArguments()` to `proceed(...)`. Without the second step the method still receives the original values.

### Example: trimming marked parameters

A `@Trim` annotation that removes leading and trailing whitespace from the `String` parameters it is placed on.

```java
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface Trim { }
```

```java
@Aspect
@Component
public class TrimAspect {

    @Around("execution(* com.acme.service..*(..))")
    public Object trimStrings(ProceedingJoinPoint joinPoint) throws Throwable {
        MappedMethodParameters params = ParameterMapper.map(joinPoint);

        for (ParameterValue p : params.getParameterValues()) {
            if (p.getAnnotation(Trim.class) != null && p.getValue() instanceof String s) {
                p.setValue(s.trim());                                  // 1. change the value
            }
        }

        return joinPoint.proceed(params.getModifiedArguments());      // 2. pass the changed values on
    }
}
```

```java
@Service
public class CustomerService {

    public String register(@Trim String name, String note) {
        return "[" + name + "][" + note + "]";
    }
}
```

```java
customerService.register("  Ada  ", "  keep  ");   // "[Ada][  keep  ]"  (only `name` is marked)
customerService.register(null, null);               // "[null][null]"     (null is left alone)
```

Only `name` is trimmed, because only it carries `@Trim`. A `null` argument is not a `String`, so the `instanceof` check
skips it.

The same pattern works for anything you want to do to an argument before the method runs, such as filling in a default,
masking a value, or replacing it with a different object.

| Type | What it gives you |
|---|---|
| `MappedMethodParameters` | `getParameterValues()`, `getParameter(i)`, `getArgument(i)`, `size()`, and `getModifiedArguments()`, the argument array after any `setValue` calls. |
| `ParameterValue` | `getName()`, `getType()`, `getAnnotation(Class)`, `getValue()` and `setValue(Object)`. |

!!! note "Parameter names"
    `getName()` returns the real parameter name only when the application is compiled with `-parameters`. Spring Boot's
    Maven parent POM and Gradle plugin turn that on by default. Without it you get `arg0`, `arg1`, and so on.

Metadata is cached per method behind soft references, so the JVM can reclaim it under memory pressure.
`ParameterMapper.map` throws an `IllegalArgumentException` if the join point is not a method execution.

## Building proxies by hand: `ProxyBuilder`

`ProxyBuilder` wraps an object in a proxy without a Spring context, which is useful in tests and in code that manages
its own objects.

```java
OrderService proxied = ProxyBuilder.withTarget(new OrderService())
        .withAspect(new AuditAspect())      // an @Aspect-annotated object
        .build();
```

* Provide **either** `@Aspect` objects **or** `org.aopalliance.aop.Advice` instances (for example a
  `MethodInterceptor`), not both. Mixing them throws an `IllegalStateException`.
* At least one aspect or advice is required.
* An `@Aspect` class with pointcut expressions needs `aspectjweaver` on the runtime classpath to parse them. Spring Boot's
  AOP starter brings it in; in a plain project add `org.aspectj:aspectjweaver` yourself.
* Without `@Aspect`, every object passed must be an `Advice`, or `build()` throws an `IllegalArgumentException`.
* `withAspects(...)` adds several in one call.

## Reference

| Class | Purpose |
|---|---|
| `WithSpringAOP` | `proxy()`: the current bean's own proxy. |
| `MethodInfo`, `MethodInfoFactory` | Cached description of the intercepted method. |
| `ThrowableInfo` | A `Throwable` together with the method that threw it. |
| `ParameterMapper`, `MappedMethodParameters`, `ParameterValue` | Named, modifiable method arguments. |
| `MethodParameterMetadata` | The cached parameter metadata `ParameterMapper` uses. |
| `ProxyBuilder` | Fluent construction of AspectJ or advice-based proxies. |

All classes are in the `ie.bitstep.mango.spring.aop` package.
