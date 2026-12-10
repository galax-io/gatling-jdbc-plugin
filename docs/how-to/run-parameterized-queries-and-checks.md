# How to query data safely and assert results under load

Use this guide when your scenario reads rows from a database, feeds session values into SQL predicates, enforces row-count bounds, or extracts columns for later steps.

## Bind session values with `queryP`

If your SQL uses session or feeder values in predicates, use `queryP` with `{name}` placeholders instead of interpolating `#{...}` directly into the SQL string.

**Scala:**

```scala
jdbc("find user")
  .queryP("SELECT id, email FROM users WHERE id = {id} AND status = {status}")
  .params("id" -> "#{userId}", "status" -> "ACTIVE")
```

**Java:**

```java
jdbc("find user")
    .queryP("SELECT id, email FROM users WHERE id = {id} AND status = {status}")
    .params(Map.of("id", "#{userId}", "status", "ACTIVE"));
```

**Kotlin:**

```kotlin
jdbc("find user")
    .queryP("SELECT id, email FROM users WHERE id = {id} AND status = {status}")
    .params(mapOf("id" to "#{userId}", "status" to "ACTIVE"))
```

If you need to bind SQL `NULL`, pass `NullParam` in Scala (`org.galaxio.gatling.jdbc.db.NullParam`) or `null` in a mutable Java/Kotlin `Map` (such as `HashMap`). Passing the string `"NULL"` binds the literal four-character text `"NULL"`.

## Assert and save result rows

If you only need to verify that the query succeeds without inspecting rows, omit `.check(...)` so the plugin drains the `ResultSet` without retaining rows in memory.

If you need to validate or reuse returned rows, attach checks with `.check(...)`:

**Scala:**

```scala
jdbc("select active users")
  .query("SELECT id AS user_id, name AS user_name FROM users WHERE active = true")
  .check(
    simpleCheck(_.nonEmpty),
    allResults.saveAs("users"),
  )
```

**Java:**

```java
jdbc("select active users")
    .query("SELECT id AS user_id, name AS user_name FROM users WHERE active = true")
    .check(
        simpleCheck(simpleCheckType.NonEmpty),
        allResults().saveAs("users")
    );
```

**Kotlin:**

```kotlin
jdbc("select active users")
    .query("SELECT id AS user_id, name AS user_name FROM users WHERE active = true")
    .check(
        simpleCheck(simpleCheckType.NonEmpty),
        allResults().saveAs("users")
    )
```

- **Avoid duplicate column names in joins**: Alias colliding columns (`SELECT u.id AS user_id, o.id AS order_id ...`). Duplicate column labels fail the request with `DuplicateColumnLabelException` before any row is read.
- **Assign or chain Java/Kotlin builders**: In Java and Kotlin, `check(...)` returns a new `QueryActionBuilder`. If you reuse a shared base builder across branches, assign the return value or chain directly instead of ignoring it:

```java
QueryActionBuilder base = jdbc("select users").query("SELECT id FROM users");
QueryActionBuilder nonEmptyCheck = base.check(simpleCheck(simpleCheckType.NonEmpty));
```

## Cap large result sets with `maxRows`

If an unbounded query could pull too many rows into memory, add `.maxRows(n)` (`n > 0`). If the query returns more than `n` rows, the plugin fails the request (`KO`) instead of truncating.

**Scala:**

```scala
jdbc("select recent events")
  .query("SELECT id, created_at FROM events ORDER BY created_at DESC")
  .maxRows(100)
  .check(simpleCheck(_.nonEmpty))
```

**Java / Kotlin:**

```kotlin
jdbc("select recent events")
    .query("SELECT id, created_at FROM events ORDER BY created_at DESC")
    .maxRows(100)
    .check(simpleCheck(simpleCheckType.NonEmpty))
```

See the [Scala DSL Reference](../reference/scala-dsl.md), [Java and Kotlin API Reference](../reference/java-kotlin-api.md), and [Checks, Results, and Diagnostics Reference](../reference/checks-and-results.md) for all signatures, LOB types, and validation rules.
