# mango4j-spring-flowsink

## Overview

FlowSink records **what your application does** as structured *flow events*, and sends them to *sinks* that you write.

* A **flow** is a unit of work, typically a request or a business operation. You mark a method with `@Flow`.
* A **step** is a part of a flow. You mark a method with `@Step`, and it is recorded inside the flow that is running.
* **Attributes** and **context values** are the facts you attach to a flow: an order id, a customer type, an HTTP status.
* A **sink** is a Spring bean that receives the events: when a flow *starts*, *completes* or *fails*. A sink can log them,
  export them, count them, or do anything else you need.

The application code only says what happened. What to do with it lives in the sinks, so you can change or add sinks
without touching the business code.

## Modules

| Artifact | What it is |
|---|---|
| `mango4j-flowsink-annotations` | The annotations (`@Flow`, `@Step`, `@OnFlowStarted` and so on). No Spring dependency. |
| `mango4j-flowsink-core` | The event model, the flow processor and the asynchronous dispatch to sinks. No Spring dependency. |
| `mango4j-spring-flowsink` | The Spring integration: `@EnableMangoFlowSink`, the aspect, the sink scanner, and the web interceptor and trace filters. |
| `mango4j-spring-flowsink-boot` | Spring Boot auto-configuration for the above. |

## How to use?

### Add the dependency

For a Spring Boot application, use the Boot module. It brings in the others.

```groovy
implementation("ie.bitstep.mango:mango4j-spring-flowsink-boot:0.99.3-SNAPSHOT")
```

```xml
<dependency>
    <groupId>ie.bitstep.mango</groupId>
    <artifactId>mango4j-spring-flowsink-boot</artifactId>
    <version>0.99.3-SNAPSHOT</version>
</dependency>
```

Without Spring Boot, depend on `mango4j-spring-flowsink` and add `@EnableMangoFlowSink` to a configuration class.

### Record a flow

```java
@Service
public class OrderService {

    @Flow("orders.place")
    public Order place(@PushAttribute("customerId") String customerId,
                       @PushContextValue("channel") String channel,
                       OrderRequest request) {
        validate(request);
        return save(request);
    }

    @Step("orders.validate")
    void validate(OrderRequest request) { ... }

    @Step("orders.save")
    Order save(OrderRequest request) { ... }
}
```

### Receive the events

```java
@FlowSink
public class OrderAuditSink {

    @OnFlowSuccess
    @OnFlowScope("orders.")
    void placed(FlowEvent event, @PullAttribute("customerId") String customerId) {
        log.info("{} placed an order, {} steps", customerId, event.events().size());
    }

    @OnFlowFailure
    void failed(FlowEvent event, Throwable error) {
        log.warn("{} failed: {}", event.name(), error.getMessage());
    }
}
```

`@FlowSink` is a Spring `@Component`, so the sink is discovered by component scanning like any other bean.

## Flows and steps

### Naming

`@Flow` and `@Step` take a `value` or a `name`; they mean the same thing.

* With `@Flow`/`@Step` on a **service method**, an unnamed flow is named after the method signature, for example
  `OrderService.place(..)`.
* With `@Flow` on a **web controller method**, an unnamed flow is named `ClassName.method`.

Give flows explicit, dotted names such as `orders.place`. Sinks use the name for [scoping](#scoping-by-flow-name).

### Nesting

Flows and steps nest. A `@Step` records a `StepEvent` (name, start and end time, elapsed time, attributes) inside the
flow that is running. A step does **not** emit its own lifecycle events. A failing step is recorded in the parent flow's
event.

A `@Flow` inside another `@Flow` emits its own events. It can fail on its own even if the caller catches the exception
and the outer flow then completes.

!!! warning "Steps outside a flow"
    A `@Step` called with no active flow is *promoted* to a flow, and the library logs that at `ERROR` level, so you
    notice. Use `@OrphanAlert` on the step method to change the level (`NONE`, `TRACE`, `DEBUG`, `INFO`, `WARN`,
    `ERROR`).

`@Kind` sets the OpenTelemetry span kind of a flow or step (`INTERNAL` by default).

### Attributes and context values

| Annotation | Where it is recorded |
|---|---|
| `@PushAttribute("key")` on a parameter | The flow's **attributes**: the facts about this unit of work. |
| `@PushContextValue("key")` on a parameter | The event **context**: facts about how it ran. |

A blank key is rejected when the application starts. For code that is not a parameter of a flow method, use the
[programmatic API](#programmatic-api).

!!! danger "Nothing is redacted"
    Attribute and context values reach **every** sink exactly as they were given: logs, exporters, your own code. Never
    push secrets, tokens or other sensitive data. Hibernate entities are refused, see
    [Safety checks](#safety-checks).

## Writing sinks

A sink is either

* a class annotated with `@FlowSink` whose methods are marked with lifecycle annotations (this page), or
* a plain Spring bean that implements `FlowSinkHandler` (one method, `handle(FlowEvent)`), which receives **every**
  event.

### Lifecycle annotations

Every flow emits events with a lifecycle of `STARTED`, then `COMPLETED` or `FAILED`.

| Annotation | Runs for |
|---|---|
| `@OnFlowStarted` | `STARTED`: before the flow method runs. |
| `@OnFlowSuccess` | `COMPLETED` only. |
| `@OnFlowFailure` | `FAILED` only. |
| `@OnFlowCompleted` | **Both** `COMPLETED` and `FAILED`: a terminal handler. |
| `@OnFlowLifecycle(X)` | The given lifecycle. It is repeatable. |
| `@OnAllLifecycles` | All three. |
| `@OnFlowNotMatched` | Events that no other handler in the same sink matched. See [fallbacks](#order-and-fallback-handlers). |

A method needs at least one of these, or it is not a handler. Annotations on the **class** restrict the lifecycles every
method can receive.

### Method parameters

Each parameter of a handler method must be bound to something, or the application fails to start with a message naming
the parameter.

| Parameter | Value |
|---|---|
| `FlowEvent` | The whole event. |
| `@PullAttribute("key")` | One attribute. |
| `@PullContextValue("key")` | One context value. |
| `@PullAllAttributes` | An unmodifiable copy of all the attributes. |
| `@PullAllContextValues` | An unmodifiable copy of all the context values. |
| `Throwable` | The failure. Only on handlers that can see failures (`@OnFlowFailure`, `@OnFlowCompleted`, or a `FAILED` lifecycle). It is `null` when `@OnFlowCompleted` runs for a success. |
| `@FlowException(Source.ROOT_CAUSE) Throwable` | The ultimate root cause instead of the exception as thrown. |

A pulled value that is not an instance of the declared type is passed as a `String` if the parameter is a `String`;
otherwise it is passed unchanged, so declare the type you pushed.

### Scoping by flow name

`@OnFlowScope` limits a sink class or a method to some flow names. It is repeatable, and the entries are combined with
OR.

| Scope | Matches |
|---|---|
| `""` (blank) | Any flow. |
| `"checkout."` (trailing dot) | Names that start with `checkout.`. |
| `"checkout"` | `checkout`, and anything starting with `checkout.`. |

A scope on both the class and the method must **both** match: the method narrows the class, it does not replace it.

### Requiring data

`@RequiredAttributes({"a", "b"})` and `@RequiredEventContext({"x"})` on a handler make it run only for events that carry
those keys.

### Order and fallback handlers

For a **failed** event, the `@OnFlowFailure` handlers of a sink run first, then the other matching handlers. A failure
handler is not invoked twice.

A handler marked `@OnFlowNotMatched` runs when no regular handler in the sink matched the event. It is not restricted by
class-level scope or lifecycle annotations, so it works as a catch-all.

### Threading

Events are delivered **asynchronously**. Every sink has its own queue and its own daemon thread, named
`mango4j-flowsink-<SinkName>`.

* A handler never slows the request down, and a slow handler never delays other sinks.
* A handler gets a **snapshot** of the event, taken when the flow ended.
* An exception thrown by a handler is logged and does not stop later events.
* Each queue holds up to **10,000** events. If a sink falls that far behind, further events for it are **dropped** with a
  warning.
* On shutdown, the queues are drained before the application context closes (waiting up to five seconds).

## Web requests

With Spring MVC, a `@Flow` on a **controller method** is handled by an interceptor that starts the flow before the
handler runs and finishes it after the response:

* it records `method`, `uri` and `mapping` of the request, and the response `status`, in the event's `http` context
* a response with status 400 or above, or an exception, is a **failed** flow; anything else is a completed one

Because the interceptor ends the flow, controller flows get their outcome from the HTTP result. Nested `@Flow` and
`@Step` calls in the service layer behave normally.

!!! warning "Asynchronous controllers"
    A controller that completes on another thread (`Callable`, `DeferredResult`) is not supported: the flow's thread
    state is gone by then, and a warning is logged. Put `@Flow` on a service-layer method instead.

### Trace context

A servlet filter (Spring MVC) or web filter (WebFlux) reads the incoming trace headers and puts them in the logging MDC
for the duration of the request:

* W3C `traceparent` and `tracestate`
* B3 single header (`b3`) and multi headers (`X-B3-TraceId`, `X-B3-SpanId`, `X-B3-ParentSpanId`)

The MDC keys are `traceId`, `spanId`, `parentSpanId`, `tracestate` and `traceparent`, so they show up in your log lines
too. Flow events pick the same values up. Header values are stripped of control characters and truncated, so a
malicious header cannot forge log lines. The MDC is restored when the request ends.

## Programmatic API

Inject `FlowContext` to add data to the **current flow** from anywhere in the call stack:

```java
@Service
public class PricingService {
    private final FlowContext flow;

    BigDecimal price(Order order) {
        flow.putAttr("currency", order.currency());
        flow.putContext("priceList", "2026-Q4");
        return ...;
    }
}
```

`putAttr`, `putAllAttrs`, `putContext` and `putAllContext` do nothing, and log at debug level, when there is no active
flow on the thread. `put` and `putAll` are shorter names for `putAttr` and `putAllAttrs`.

## Safety checks

By default every attribute and context value is checked, and **Hibernate entities and proxies are refused**, including
ones nested in collections, maps and arrays (bounded depth and size). An entity pushed into a flow could trigger lazy
loading in the sink's thread, outside any transaction, or expose a whole object graph.

The default `FlowAttributeValidator` throws an `IllegalArgumentException` (log level `ERROR`). To log instead, declare
your own bean and mark it `@Primary`:

```java
@Bean
@Primary
FlowAttributeValidator lenientFlowAttributeValidator() {
    return new HibernateEntityDetector(HibernateEntityLogLevel.WARN);   // or INFO
}
```

Without `@Primary` there are two validators and the application fails to start.

A `@Flow` and a `@Step` on the **same method** is a startup error.

## Spring Boot auto-configuration

`mango4j-spring-flowsink-boot` registers, as needed by the classpath:

| Auto-configuration | Registers |
|---|---|
| `MangoFlowSinkAutoConfiguration` | The core beans and aspect (always). |
| `MangoServletFlowAutoConfiguration` | The MVC interceptor, when Spring MVC is present. |
| `MangoServletTraceAutoConfiguration` | The servlet trace filter, when the Servlet API is present. |
| `MangoWebFluxTraceAutoConfiguration` | The WebFlux trace filter, when WebFlux is present. |

The trace filters and the interceptor each back off if you define a bean with the same name
(`mangoTraceContextFilter`, `mangoWebFluxTraceContextFilter`, `mangoFlowWebInterceptorConfigurer`).

Without Boot, `@EnableMangoFlowSink` imports the same configurations, chosen by what is on the classpath. It also
enables `@EnableAspectJAutoProxy(proxyTargetClass = true, exposeProxy = true)`.

### Turning it off

`FlowProcessorSupport` has a switch. Inject it and call `setEnabled(false)` to stop flows being recorded, for example in
a test.

## Ordering

`FlowAspect` has the order `Ordered.HIGHEST_PRECEDENCE + 1`, so it runs outside your own aspects and just inside
[`@LoggableMethod`'s logging aspect](../logging/custom-config.md#aspect-ordering) (`HIGHEST_PRECEDENCE`). The MVC
interceptor that starts a controller flow is registered at `HIGHEST_PRECEDENCE + 100`, ahead of application
interceptors, so the flow exists before any of them run. Order your own aspects or interceptors with `@Order` or
`Ordered`, relative to those values.

## Things to know

* `@Flow` and `@Step` are applied by Spring AOP, so they work on calls made **through the Spring proxy**. A call from one
  method to another on `this` is not intercepted. Use
  [`WithSpringAOP.proxy()`](../aop/aop.md#calling-your-own-proxy-withspringaop) to call through the proxy.
* Handler methods must be invocable on the bean (not private, and not hidden by a proxy), or the sink is skipped with a
  warning at startup.
* A `FlowSinkHandler` bean that is also annotated `@FlowSink` is registered once, through its annotations.
