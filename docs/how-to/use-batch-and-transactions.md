# How to group multi-step writes into atomic database transactions

Use this guide when multiple inserts or updates must commit or roll back together in one virtual-user request.

## Run a batch transaction with `batch(...)`

Use `jdbc(...).batch(...)` to combine `insertInto(...)` and `update(...)` operations inside a single plugin-managed transaction. Do **not** set `autoCommit=false` on `HikariConfig`; the plugin rejects `autoCommit=false` at startup.

**Scala:**

```scala
jdbc("provision and update user").batch(
  insertInto("users", Columns("id", "name", "status"))
    .values("id" -> "#{userId}", "name" -> "#{userName}", "status" -> "NEW"),
  update("users")
    .set("status" -> "ACTIVE")
    .where("id = {targetId}", "targetId" -> "#{userId}"),
)
```

**Java:**

```java
jdbc("provision and update user").batch(
    insertInto("users", "id", "name", "status")
        .values(Map.of("id", "#{userId}", "name", "#{userName}", "status", "NEW")),
    update("users")
        .set(Map.of("status", "ACTIVE"))
        .where("id = {targetId}", Map.of("targetId", "#{userId}"))
);
```

**Kotlin:**

```kotlin
jdbc("provision and update user").batch(
    insertInto("users", "id", "name", "status")
        .values(mapOf("id" to "#{userId}", "name" to "#{userName}", "status" to "NEW")),
    update("users")
        .set(mapOf("status" to "ACTIVE"))
        .where("id" to "#{userId}") // wait: see correct where syntax below
)
```

Wait—let's make sure that Kotlin snippet uses exact valid syntax! Notice I caught myself drafting a comment in code. Let's write clean, exact Kotlin:
```kotlin
jdbc("provision and update user").batch(
    insertInto("users", "id", "name", "status")
        .values(mapOf("id" to "#{userId}", "name" to "#{userName}", "status" to "NEW")),
    update("users")
        .set(mapOf("status" to "ACTIVE"))
        .where("id = {targetId}", mapOf("targetId" to "#{userId}"))
)
```

## Choose the right `update` predicate

- **If the filter uses session or feeder values**, use the parameterized `where(clause, params)` overload shown above. Do not place `#{...}` inside the clause string; the builder rejects `#{` at scenario-build time.
- **If a `where` parameter name matches a `set` column name**, rename the `where` placeholder (for example, `targetId` instead of `id`). Colliding names are rejected at build time.
- **If the filter is constant**, pass a plain string without `#{...}`:
  - Scala: `update("users").set("status" -> "ARCHIVED").where("status = 'OLD'")`
  - Java / Kotlin: `update("users").set(Map.of("status", "ARCHIVED")).where("status = 'OLD'")`
- **If you want to update every row**, omit `where` and end with `.all` (Scala) or `.all()` (Java / Kotlin):
  - Scala: `update("users").set("status" -> "ACTIVE").all`
  - Java / Kotlin: `update("users").set(Map.of("status", "ACTIVE")).all()`

## Minimize prepared-statement groups when ordering allows

The plugin executes batch operations in the exact order you declare them and groups only **adjacent** operations that share identical SQL text into one `PreparedStatement` batch:

- Ordering `A, B, A` runs as **3** groups.
- Ordering `A, A, B` runs as **2** groups.

If your scenario does not depend on interleaving `A` and `B`, place operations with identical SQL next to each other to reduce statement round-trips. Grouping does not alter transaction boundaries: all operations in `batch(...)` still commit or roll back together.

## Run arbitrary transactional SQL with `rawSql`

If your transaction includes statements not supported by `batch(...)` (such as `DELETE` or database-specific DDL/DML), place the entire `BEGIN; ...; COMMIT;` block in a single `rawSql(...)` action:

```scala
jdbc("transactional delete")
  .rawSql("BEGIN; DELETE FROM audit_log WHERE user_id = #{userId}; COMMIT;")
```

Do not split `BEGIN` and `COMMIT` across separate Gatling `.exec(...)` steps; connections are not pinned to virtual users across actions.

See [Pool Transactions and Concurrency](../explanation/pool-transactions-and-concurrency.md) for why cross-action transactions cannot work over a shared connection pool.
