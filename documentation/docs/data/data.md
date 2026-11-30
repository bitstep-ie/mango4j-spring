# mango4j-spring-data

## Overview

`mango4j-spring-data` has helpers for Spring Data. At the moment it contains one class, `OffsetLimitPageable`: a
`Pageable` that you describe with a **row offset and a row limit** instead of a page number and a page size.

That fits APIs that expose `offset` and `limit` query parameters, where the offset is not always a multiple of the
limit. A standard `PageRequest` can only start at `pageNumber * pageSize`, so it cannot express "10 rows starting at row
25".

## How to use?

### Add the dependency

```groovy
implementation("ie.bitstep.mango:mango4j-spring-data:0.99.3-SNAPSHOT")
```

```xml
<dependency>
    <groupId>ie.bitstep.mango</groupId>
    <artifactId>mango4j-spring-data</artifactId>
    <version>0.99.3-SNAPSHOT</version>
</dependency>
```

The module depends on `spring-boot-starter-data-jpa`, so it is intended for Spring Data JPA applications.

### Create a `Pageable`

```java
Pageable first   = OffsetLimitPageable.of(0, 20);                     // rows 0..19
Pageable odd     = OffsetLimitPageable.of(25, 10);                    // rows 25..34
Pageable sorted  = OffsetLimitPageable.of(25, 10, Sort.by("createdAt").descending());
```

Pass it to any Spring Data repository method that accepts a `Pageable`:

```java
public interface OrderRepository extends JpaRepository<Order, Long> {
    Page<Order> findByStatus(OrderStatus status, Pageable pageable);
}

Page<Order> page = orders.findByStatus(OrderStatus.OPEN, OffsetLimitPageable.of(offset, limit));
```

A REST endpoint that takes `offset` and `limit` maps straight onto it:

```java
@GetMapping("/orders")
public List<Order> list(@RequestParam(defaultValue = "0") long offset,
                        @RequestParam(defaultValue = "20") int limit) {
    return orders.findAll(OffsetLimitPageable.of(offset, limit)).getContent();
}
```

## Behaviour

| Method | Result |
|---|---|
| `of(offset, limit)` | Unsorted. |
| `of(offset, limit, sort)` | A `null` sort is treated as `Sort.unsorted()`. |
| `getOffset()` | The offset you gave. This is the value Spring Data uses to position the query. |
| `getPageSize()`, `getLimit()` | The limit you gave. |
| `getPageNumber()` | `offset / limit`, rounded down. For an offset that is not a multiple of the limit this is the page the offset falls in, not an exact position. |
| `next()` | The same limit, with the offset moved on by `limit`. |
| `previousOrFirst()` | The offset moved back by `limit`, but never below 0. |
| `first()` | The same limit, with the offset set to 0. |
| `withPage(n)` | The offset set to `n * limit`. |
| `hasPrevious()` | `true` when the offset is greater than 0. |

`next()` and `previousOrFirst()` keep the offset's remainder: from offset 25 with a limit of 10, `next()` starts at 35
and `previousOrFirst()` starts at 15.

### Validation

The factory methods throw an `IllegalArgumentException` when:

* `offset` is negative, or
* `limit` is zero or negative.

Instances are immutable and have value-based `equals` and `hashCode`.

## Reference

`ie.bitstep.mango.spring.jpa.OffsetLimitPageable`
