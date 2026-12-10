# How to execute stored procedures and pass OUT parameters downstream

Use this guide to invoke stored procedures with IN and optional OUT parameters and reuse OUT values in later scenario actions.

## Call a procedure with IN parameters only

**Scala:**

```scala
jdbc("register audit event")
  .call("record_event")
  .params("userId" -> "#{userId}", "eventType" -> "LOGIN")
```

**Java:**

```java
jdbc("register audit event")
    .call("record_event")
    .params(Map.of("userId", "#{userId}", "eventType", "LOGIN"));
```

**Kotlin:**

```kotlin
jdbc("register audit event")
    .call("record_event")
    .params(mapOf("userId" to "#{userId}", "eventType" to "LOGIN"))
```

If the procedure takes no parameters, pass empty `.params()` in Scala, `.params(Map.of())` in Java, or `.params(emptyMap())` in Kotlin.

## Capture OUT parameters into the Gatling session

Chain `.outParams(...)` mapping each OUT parameter name to its `java.sql.Types` constant. After execution, each OUT parameter value is saved in the virtual user's `Session` under its parameter name.

**Scala:**

```scala
import java.sql.Types

val callAndVerify =
  exec(
    jdbc("allocate order id")
      .call("allocate_order")
      .params("customerId" -> "#{customerId}")
      .outParams("orderId" -> Types.BIGINT)
  ).exec(
    jdbc("fetch allocated order")
      .queryP("SELECT id, status FROM orders WHERE id = {id}")
      .params("id" -> "#{orderId}")
      .check(simpleCheck(_.nonEmpty))
  )
```

**Java:**

```java
import java.sql.Types;
import java.util.Map;

var callAndVerify =
    exec(
        jdbc("allocate order id")
            .call("allocate_order")
            .params(Map.of("customerId", "#{customerId}"))
            .outParams(Map.of("orderId", Types.BIGINT))
    ).exec(
        jdbc("fetch allocated order")
            .queryP("SELECT id, status FROM orders WHERE id = {id}")
            .params(Map.of("id", "#{orderId}"))
            .check(simpleCheck(simpleCheckType.NonEmpty))
    );
```

**Kotlin:**

```kotlin
import java.sql.Types

val callAndVerify =
    exec(
        jdbc("allocate order id")
            .call("allocate_order")
            .params(mapOf("customerId" to "#{customerId}"))
            .outParams(mapOf("orderId" to Types.BIGINT))
    ).exec(
        jdbc("fetch allocated order")
            .queryP("SELECT id, status FROM orders WHERE id = {id}")
            .params(mapOf("id" to "#{orderId}"))
            .check(simpleCheck(simpleCheckType.NonEmpty))
    )
```

- **Schema-qualified procedures**: Names up to 3 dot-separated segments (such as `my_schema.allocate_order`) pass `SqlIdentifier` validation. Avoid `{`, `}`, or NUL characters in procedure names.
- **No check DSL on `call`**: `DBCallActionBuilder` does not accept `.check(...)`; validate returned OUT values in a subsequent `.exec(...)` block or query step.
- **Update counts**: `call(...)` does not surface `executeUpdate` row counts; use `JDBCClient.executeUpdate` or `JDBCClient.batch` if you need update counts.
