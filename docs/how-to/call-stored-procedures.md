# How to execute stored procedures and functions and pass OUT parameters downstream

Use this guide to invoke stored procedures and functions with IN and optional OUT parameters and reuse OUT values in later scenario actions.

- `call("name")` builds the text `CALL name (…)` for you. Use it for a procedure.
- `rawCall("text")` sends the text of the call you write, JDBC escape forms included. Use it for a function, or for any call that `call` cannot express.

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
    .param("userId", "#{userId}")
    .param("eventType", "LOGIN");
```

**Kotlin:**

```kotlin
jdbc("register audit event")
    .call("record_event")
    .param("userId", "#{userId}")
    .param("eventType", "LOGIN")
```

The arguments take their positions in the order you write them: the order of the pairs in Scala, the order of the `.param` calls in Java and Kotlin. A `String` value may hold Gatling EL; any other value is bound as it is, and `null` binds SQL `NULL`.

The Java and Kotlin overloads `params(Map)` and `outParams(Map)` of `call` are deprecated. They take the order of the map, and `Map.of` keeps no order, so arguments may land on the wrong positions. Replace them with `.param` and `.outParam`.

If the procedure takes no parameters, pass empty `.params()` in Scala. In Java and Kotlin, write the call yourself with `rawCall("CALL record_heartbeat()")`; the deprecated `.params(Map.of())` still works.

## Capture OUT parameters into the Gatling session

Declare each OUT parameter with its `java.sql.Types` constant: `.outParams(...)` in Scala, `.outParam(...)` in Java and Kotlin. After execution, each OUT parameter value is saved in the virtual user's `Session` under its parameter name.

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
            .param("customerId", "#{customerId}")
            .outParam("orderId", Types.BIGINT)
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
            .param("customerId", "#{customerId}")
            .outParam("orderId", Types.BIGINT)
    ).exec(
        jdbc("fetch allocated order")
            .queryP("SELECT id, status FROM orders WHERE id = {id}")
            .params(mapOf("id" to "#{orderId}"))
            .check(simpleCheck(simpleCheckType.NonEmpty))
    )
```

`call` writes the IN parameters first and the OUT parameters after them, whatever order the calls are mixed in: `CALL allocate_order ({customerId}, orderId =>{orderId})`. A procedure that declares an OUT parameter before an IN one needs `rawCall`.

On PostgreSQL, list the OUT parameters in the order the procedure declares them. The driver hands the values out by position, so two OUT parameters of the same type listed the other way round swap their values without an error.

## Call a function, or write the call text yourself, with `rawCall`

`rawCall` takes the whole text of the call, the way `rawSql` takes a statement. Each value is a `{name}` placeholder, bound by name from `.params` and `.outParams`. The text sets the position of every argument, so the order of a map does not matter here and `Map.of` is fine.

Three forms reach the driver as written, with each `{name}` replaced by `?`:

| Form | Example |
|---|---|
| JDBC escape form | `{call compute_totals({customerId}, {total}, {currency})}` |
| Escape form with a return value | `{ {total} = call order_total({orderId}) }` |
| Plain call | `CALL archive_orders({before})` |

**Scala:**

```scala
import java.sql.Types

jdbc("compute totals")
  .rawCall("{call compute_totals({customerId}, {total}, {currency})}")
  .params("customerId" -> "#{customerId}")
  .outParams("total" -> Types.NUMERIC, "currency" -> Types.VARCHAR)
```

**Java:**

```java
import java.sql.Types;
import java.util.Map;

jdbc("compute totals")
    .rawCall("{call compute_totals({customerId}, {total}, {currency})}")
    .params(Map.of("customerId", "#{customerId}"))
    .outParams(Map.of("total", Types.NUMERIC, "currency", Types.VARCHAR));
```

**Kotlin:**

```kotlin
import java.sql.Types

jdbc("compute totals")
    .rawCall("{call compute_totals({customerId}, {total}, {currency})}")
    .params(mapOf("customerId" to "#{customerId}"))
    .outParams(mapOf("total" to Types.NUMERIC, "currency" to Types.VARCHAR))
```

`.params` and `.outParams` are both optional, and a second call replaces the first. As with `call`, each OUT value is saved in the session under its name.

- **A return value needs a name.** Write `{ {total} = call order_total({orderId}) }` and declare `total` in `.outParams`. A text that starts with `{? = call` is refused: the value would have no name to be saved under.
- **Write every value as `{name}`.** A bare `?` is not looked for, so it shifts the positions of the placeholders after it.
- **Gatling EL in the text becomes part of the SQL**, as in `rawSql`: `rawCall("{call f(#{userId})}")` builds a new statement text for every value. Pass data through `{name}` and `.params`.
- **Mistakes in the text are caught before the database.** The request is KO and takes no connection when a placeholder is bound by neither `.params` nor `.outParams` or has no closing `}`, when an IN or OUT name is not in the text, or when a name is in both (INOUT parameters are not supported).

## PostgreSQL: function or procedure

PostgreSQL calls functions and procedures with different texts, and the plugin does not choose for you:

| What you call | Use | Why |
|---|---|---|
| Procedure (`CREATE PROCEDURE`) | `call(...)`, or `rawCall("CALL p({a}, {o})")` | PostgreSQL refuses the escape form for a procedure (`42809`). |
| Function with OUT parameters (`CREATE FUNCTION … OUT …`) | `rawCall("{call f({a}, {o})}")` | `CALL` refuses a function (`42809`); the driver turns the escape form into `SELECT * FROM f(…)`. |
| Function that returns a value | `rawCall("{ {r} = call f({a}) }")` | The return value is read as the OUT parameter `r`. |

In `rawCall`, write the OUT placeholders in the order the function or procedure declares them; the driver reads the values by position.

## Notes

- **Schema-qualified procedures**: Names up to 3 dot-separated segments (such as `my_schema.allocate_order`) pass `SqlIdentifier` validation in `call`. Avoid `{`, `}`, or NUL characters in procedure names. `rawCall` does not validate names: the text is yours.
- **No check DSL on `call` or `rawCall`**: neither builder accepts `.check(...)`; validate returned OUT values in a subsequent `.exec(...)` block or query step.
- **Update counts**: `call(...)` and `rawCall(...)` do not surface row update counts to the Gatling session. To verify database side effects such as inserted or updated rows, run a follow-up `queryP(...).check(...)` step against the affected table.
