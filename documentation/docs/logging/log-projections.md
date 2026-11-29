# mango4j-spring-logging - Log Projections

## Overview

[`@LoggableClass`](annotations-core.md#logging-objects-loggableclass) needs the class to be yours to annotate. For a class that is not (a JPA entity you want to keep free of
logging concerns, a type from a library, a generated class), write a **projection**: a separate class that says which
fields of the original to log. Register it as a Spring bean and the framework uses it wherever it meets an instance of
the original.

```java
// the class being logged, left as it is
public class CardPayment {
    private String cardNumber;
    private String holder;
    private Instant createdAt;

    @JsonProperty("cardNumber")
    public String getCardNumber() { return cardNumber; }
    @JsonProperty("holder")
    public String getHolder() { return holder; }
    ...
}

// the projection
@Component
@LoggableClass
public class CardPaymentLogProjection implements LogProjection<CardPayment> {

    @LoggableField
    @Mask(masker = PanMasker.class)
    private String cardNumber;

    @LoggableField(name = "name")
    private String holder;

    public void setCardNumber(String cardNumber) { this.cardNumber = cardNumber; }
    public void setHolder(String holder) { this.holder = holder; }

    @Override
    public Class<CardPayment> getProjectedType() { return CardPayment.class; }
}
```

A `CardPayment` argument or return value is now logged as `{ "cardNumber": "************1234", "name": "A. Holder" }`,
and `createdAt` is not logged. The projection uses the same annotations as any `@LoggableClass`: `@LoggableField`
(`name`, `truncateLen`, `view`), `@Mask`, `@Converter`, `@LoggableFieldView`.

## How the values are copied

The framework creates a new instance of the projection for each logged object and copies values from the original into
it, then logs the projection as an ordinary `@LoggableClass`. For that to work:

| Requirement | Detail |
|---|---|
| Public no-arg constructor on the projection | Otherwise logging the object fails with `Target LogProjection class(...) must have a public no-arg constructor` (the log carries that message in place of the object). |
| A `@LoggableField` field on the projection, with a setter | Only fields with `@LoggableField` are filled, and each needs a public setter named after the field. |
| A `@JsonProperty("name")` getter on the original | The field on the projection is matched to the original by the **`@JsonProperty` value**, so it must equal the projection's field name. It goes on the getter, or on the field if there is a `getX()` method. A property with no `@JsonProperty` on the original is not copied, and the projection's field stays `null`. |

!!! note "Field names versus output names"
    The projection's field name is the key that matches the original's `@JsonProperty`. The name that is *logged*
    is the projection's `@LoggableField(name = ...)`, then its own `@JsonProperty`, then the field name.

A field whose type is itself another projection class is projected too, so a projection can nest. `List` and `Map`
fields are converted element by element. Other generic types are not supported and log a warning, leaving the field
`null`. A value that cannot be assigned to the field is logged as a warning and the field is left `null`; the rest of
the object is still logged.

## Taking full control: `LogProjectionToMap`

If the copying rules do not suit, also implement `LogProjectionToMap` on the projection and build the map yourself.
The field copying is skipped and the returned map is logged as it is:

```java
@Component
@LoggableClass
public class CardPaymentLogProjection implements LogProjection<CardPayment>, LogProjectionToMap<CardPayment> {

    @Override
    public Class<CardPayment> getProjectedType() { return CardPayment.class; }

    @Override
    public Map<String, Object> toMap(CardPayment payment) {
        return Map.of("last4", payment.getCardNumber().substring(payment.getCardNumber().length() - 4));
    }
}
```

!!! warning "You are responsible for masking"
    Annotations such as `@Mask` are not applied to what `toMap` returns. Only put in the map what is safe to log.

## Rules

* The projection must be a Spring bean and must be annotated `@LoggableClass`. A projection without the annotation is
  ignored.
* A projection applies to exactly the class `getProjectedType()` returns, not to its subclasses. Register one per
  class.
* If the original class is itself annotated `@LoggableClass`, or implements `ToLoggable`, that is used and the
  projection is not consulted.
* There is one projection per projected type. If two beans project the same type, one of them wins.
* Projections are discovered when the application context starts, by `LogProjectionRegistrar`. In a plain-Java use of
  `mango4j-logging-core` register them with `LogProjectionRegistry.register(...)`.

## What next?

* [Core annotations](annotations-core.md): `@LoggableField`, `@Mask`, `@Converter` and views, which a projection uses
  like any `@LoggableClass`
