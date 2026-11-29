# mango4j-spring-logging - Core Annotations

!!! warning "Spring AOP"
    This framework relies on Spring AOP, therefore any method calls need to cross service boundaries or be called via a
    `WithAOP<>proxy()` in order to be intercepted by Spring AOP.

## Annotations at a glance

| Annotation | On | What it changes in the log |
|---|---|---|
| [`@LoggableMethod`](#annotate-loggable-methods) | method | Logs the call: `source`, `params`, `called`, `responsetime`, and optionally `response`. Controls correlation tracking and exception output. |
| [`@LoggableParam`](#logging-parameters-loggableparam) | parameter | Adds the argument to `params` under a name. Without it an argument is not logged. |
| [`@LoggableClass`](#logging-objects-loggableclass) | class | Makes instances of the class loggable as a JSON object of their fields. |
| [`LogProjection`](log-projections.md) | a bean | Describes how to log a class you cannot annotate, such as a JPA entity or a library type. |
| [`@LoggableField`](#choosing-fields-loggablefield) | field, getter | Includes the field, and sets its name, truncation and view. |
| [`@LoggableFieldView`](#views-loggableview-and-loggablefieldview) | field | Puts the field in the named views. |
| [`@Mask`](#masking-and-converting-mask-and-converter) | field, parameter | Masks the value. |
| [`@Converter`](#masking-and-converting-mask-and-converter) | field, parameter | Replaces the value with a converted one. |
| [`@LoggableLevel`](#log-level-of-an-exception-loggablelevel) | exception class | Sets the log level used when that exception is logged. |
| [`@OnException`](exception-logging.md) | method | What to log for particular exception types. |

## Annotate loggable classes

A class annotated `@LoggableClass` can be logged as a JSON object. See [logging objects](#logging-objects-loggableclass) for
which fields are included. For a class you cannot annotate, see [log projections](log-projections.md).

```java
@Service
@LoggableClass
public class FunService {
```

!!! note
    This works on any Java class.

## Annotate loggable methods

```java
@LoggableMethod
public void funMethod() {
```

!!! note
    This works on any type of method with the exception of private methods.

### LoggableMethod parameters

* isolated, default false

    Causes a log message on return from this method even if it's nested inside an existing @LoggableMethod

* tracking, default TrackingType.TRACK
    * TRACK, Track the flow by keeping the current tracking cookie (correlation id)
    * DONT_TRACK, Don't track the flow (clear the correlation id)
    * SPLIT, Split from the flow (new correlation id)
    * TRAIL, Create a trail from the flow to a new flow (previous correlation id + new correlation id)

* logReturn, default false

    If set to true will log the response from the method

* logException, default `{ CLASS_NAME, MESSAGE, CAUSE, EXCEPTION, STACK_TRACE }`

    What to log when this method throws, as an array of `ExceptionDetail` values. `{}` logs nothing about the
    exception. `@OnException` and global rules can override it per exception type. See
    [exception logging](exception-logging.md) for the values, the output, and how an exception is logged once, at the
    method that threw it.

    ```java
    @LoggableMethod(logException = { ExceptionDetail.CLASS_NAME })
    public void funMethodThatThrows() {
    ```

    !!! warning "Changed from a boolean"
        `logException = true` and `logException = false` no longer compile. See
        [moving from the boolean](exception-logging.md#moving-from-the-boolean).

* forceErrorOnException default false

    If set to true will force log level to ERROR

### Examples

Logs the response from the method:

```java
@LoggableMethod(logReturn = true)
public int funMethodWithReturn() {
```

Loggable parameters into methods:

```java
@LoggableMethod(logReturn = true)
public int funMethodWithParametersAndResponse(@LoggableParam(name = "hiParam") String serviceParam) {
```

### What a logged method contains

| Key | Present when |
|---|---|
| `source` | Always. See [the `source` node](#the-source-node). |
| `params` | The method has at least one [`@LoggableParam`](#logging-parameters-loggableparam). |
| `called` | The method called other `@LoggableMethod`s that were logged under it. They are nested here, each with its own `source`. |
| `response` | `logReturn = true` and the method returned a non-null value. A `ResponseEntity` or other `HttpEntity` is unwrapped to its body. |
| `responsestatus` | `logReturn = true` and the method returned a `ResponseEntity`: the HTTP status code, as a string. |
| `exception`, `stacktrace` | The method threw and `logException` asks for them. See [exception logging](exception-logging.md). |
| `responsetime` | Always. Milliseconds the call took. |

## Logging parameters: `@LoggableParam`

A parameter is only logged when it carries `@LoggableParam`. The arguments of the call appear under `params`:

```java
@LoggableMethod
public Order place(@LoggableParam(name = "customer") String customerId,
                   @LoggableParam(name = "notes", truncateLen = 20) String notes,
                   String internalToken) {         // not logged
```

```json
"params": { "customer": "C-1001", "notes": "Leave at the front d..." }
```

| Attribute | Default | Effect |
|---|---|---|
| `name` | none (required) | The key under `params`. If it is empty the parameter's own name is used, which is the real name only when the code is compiled with `-parameters`, and `arg0`, `arg1`, ... otherwise. |
| `truncateLen` | `0` (off) | Shortens the value to at most this many characters, ending in `...`. A collection is truncated item by item, and a `byte[]` is Base64 encoded first. |
| `view` | `ALL` | How an object argument is rendered. See [views](#views-loggableview-and-loggablefieldview). |

`@Mask` and `@Converter` can sit on the same parameter. See [masking and converting](#masking-and-converting-mask-and-converter).

## Logging objects: `@LoggableClass`

An argument or return value is logged as a JSON object of its fields when its class is annotated `@LoggableClass`.
Without the annotation the value is logged as it is, by its own conversion (`toString` for most types).

```java
@LoggableClass
public class Order {

    @LoggableField
    private String id;

    @LoggableField(name = "total", truncateLen = 12)
    private String totalDescription;

    private String internalNote;        // not logged
}
```

```json
{ "id": "O-77", "total": "EUR 120.00..." }
```

| `style` | Fields logged |
|---|---|
| `DEFAULT` | Only those annotated `@LoggableField`. |
| `ALL` | Every non-static field, plus any `@LoggableField` getter. `@LoggableField` still customises the ones it is on. |

* Superclass fields are included too, when the superclass is also `@LoggableClass`.
* A field whose value is itself a `@LoggableClass` is logged as a nested object. Collections and maps of them are
  converted element by element.
* A field whose value is `null` is left out of the object.
* A getter can be annotated instead of a field: `@LoggableField` on `getTotal()` logs the property `total`. A getter
  is only logged when it is annotated, even with `style = ALL`.
* An exception class annotated `@LoggableClass` logs its fields under `exception` when `EXCEPTION` is selected. See
  [exception logging](exception-logging.md).

## Choosing fields: `@LoggableField`

`@LoggableField` includes a field (or getter) and adjusts how it is logged:

| Attribute | Default | Effect |
|---|---|---|
| `name` | the field name | The key in the JSON object. When empty, a non-empty Jackson `@JsonProperty` value is used, then the Java field name. |
| `truncateLen` | `0` (off) | Shortens the value as for `@LoggableParam`. |
| `view` | `ALL` | How the field's value is rendered when it is itself an object. See below. |

## Views: `LoggableView` and `@LoggableFieldView`

A view lets the same class be logged as a small summary in one place and in full in another.

| `LoggableView` | Meaning |
|---|---|
| `ALL` | Everything: all the logged fields. The default. |
| `ID` | Only `{"id": ...}`. The value's class must implement `Identifiable`, otherwise the log carries a message saying so instead. |
| `KEY`, `STATUS` | Only the fields that are tagged with that view. |

You choose the view where the object is *referenced*, with `view` on `@LoggableParam` or `@LoggableField`. You tag
which fields of the referenced class belong to each view with `@LoggableFieldView`:

```java
@LoggableClass
public class Customer {

    @LoggableField
    @LoggableFieldView(LoggableView.KEY)
    private String reference;

    @LoggableField
    private String name;
}

@LoggableClass
public class Order {

    @LoggableField(view = LoggableView.KEY)     // log the customer's KEY fields only
    private Customer customer;
}
```

```json
{ "customer": { "reference": "C-1001" } }
```

`@LoggableFieldView` takes one or several views, and a field is always in `ALL`.

## Masking and converting: `@Mask` and `@Converter`

Both go on a parameter that has `@LoggableParam`, or on a field that has `@LoggableField`.

```java
@LoggableField
@Mask(masker = PanMasker.class)
private String cardNumber;

@LoggableField
@Converter(converter = CollectionToSize.class)
private List<Item> items;                // logged as its size
```

* `@Mask` takes a `Masker`. `mango4j-utils` supplies `PanMasker`, `IdMasker`, `FullMasker` and list variants.
* `@Converter` takes a `UnaryOperator<Object>`. `CollectionToSize` is provided.

Only one of these transforms applies to a value. The order is: mask, then convert, then truncate, then view. If a
value has a `@Mask` and also a `truncateLen`, it is masked and the `truncateLen` is not used.

## Log level of an exception: `@LoggableLevel`

The default level for an exception is `ERROR` for a `RuntimeException`, `WARN` for a checked exception, and `INFO`
for common request validation failures. Annotate an exception class to choose its own:

```java
@LoggableLevel(level = Level.INFO)
public class CardDeclinedException extends Exception { ... }
```

It is read from the exception's class, including its superclasses. `@LoggableMethod(forceErrorOnException = true)`
takes precedence and always logs at `ERROR`. A custom [`ExceptionLogLevelStrategy`](custom-config.md) replaces both.

## The `source` node

Every log entry, and every nested call in `called`, says where it comes from in a `source` node:

```json
"source": { "package": "com.acme.orders", "class": "OrderService", "method": "place", "line": 42 }
```

| Key | Value |
|---|---|
| `package` | The package of the class that declares the method. Left out for a class in the default package. |
| `class` | The class that declares the method, without its package. For an inherited method it is the superclass that declares it, and for an interface call it is the implementation, so it names the code that really runs. A nested class is written `Outer$Inner`. |
| `method` | The method name. |
| `line` | The first line of the method, from the line numbers the compiler recorded in the class file. Left out when the class was compiled without line numbers (`-g:none`) or its bytes cannot be read. |

`line` helps when the version of a library on the classpath is not the one you think it is: the number moves when the
code above the method changes, so a log whose `line` does not match your source points at a different build. Stack
trace frames carry their own `line`, for the line that threw.

!!! note "Changed from `method`"
    Earlier output had a flat `"method": "OrderService.place"`, with the simple class name and no package. It is
    replaced by this node.

## Customisation & Configuration

See [custom configuration](custom-config.md) for the beans you can provide or override: the logger adapter, the
exception log level, and the exception detail rules.
