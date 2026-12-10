# About connection pooling, transactions, and safety design

Several constraints in `gatling-jdbc-plugin` exist because silent misbehavior in a load test is worse than a loud failure. This page explains the reasoning behind the plugin's transaction model, batch grouping rules, builder immutability, and injection/secret safeguards.

## Why `autoCommit=false` is rejected at startup

Users migrating from application frameworks sometimes configure `hikariConfig.setAutoCommit(false)` expecting to begin a transaction in one Gatling `.exec(...)` action, run a few queries, and commit in a later action.

Over a shared HikariCP pool in Gatling, that pattern cannot work:

- Connections are checked out per JDBC action and returned to the pool as soon as that action finishes. Virtual users never pin a connection across scenario steps.
- HikariCP rolls back any dirty connection with `autoCommit=false` when it is returned to the pool.

Leaving `autoCommit=false` allowed earlier versions to report `OK` for writes that HikariCP immediately rolled back on check-in — a silent data-loss bug. Rejecting `autoCommit=false` at protocol startup prevents false-positive runs while pointing to the two patterns that actually commit: `batch(...)` (one plugin-managed transaction per request) and a single `rawSql(...)` action containing the full `BEGIN; ...; COMMIT;` block.

Inside `batch(...)` and `executeSelectDiscard(...)`, the plugin itself manages a scoped `TransactionScope` that temporarily sets `autoCommit=false`, executes, commits, and restores `autoCommit`. If a rollback fails after a primary error, JDBC semantics say restoring `autoCommit=true` would commit the partial transaction; instead, the plugin evicts the broken connection from HikariCP and attaches the cleanup error as suppressed onto the original exception so the root cause is never hidden.

## Why batch preserves order and groups only adjacent statements

An earlier optimization grouped all batch items with the same SQL text across the entire `batch(...)` call, silently reordering interleaved statements. If a user wrote `insert A, update B, insert A`, reordering changed the database state the scenario intended to test.

Since 1.3.0, `JDBCClient.batch` executes statements in the exact order declared (`contiguousSqlRuns`) and merges statements into a single `PreparedStatement.addBatch()` / `executeBatch()` group **only when they are adjacent** and share identical SQL text. Thus `A, B, A` executes as three groups, while `A, A, B` executes as two. The trade-off is predictable semantics: the plugin never alters execution order behind your back, while authors who want fewer round-trips can place identical statements next to each other when order permits.

## Why Java `QueryActionBuilder.check(...)` is immutable

Before 1.3.0, the Java `QueryActionBuilder.check(...)` mutated an internal list on the builder. When a test author extracted a shared base query and derived two scenario branches with different checks, both branches mutated the same underlying builder and corrupted each other's assertions.

Making `QueryActionBuilder.check(...)` return a new instance (matching Scala case-class `copy` semantics) isolates shared base builders so branches stay independent. The trade-off is that callers who invoke `builder.check(...)` as a void-style statement and discard the return value no longer attach any check; assigning or chaining the returned builder is required.

## Why `"NULL"` is no longer a magic sentinel

Before 1.5.0, `SQL.withParamsMap` treated the four-character string `"NULL"` as SQL `NULL`. That prevented scenarios from storing or querying the literal text `"NULL"` (for example, names or test payloads) and diverged from how JDBC drivers handle strings. Removing the sentinel lets `"NULL"` round-trip verbatim as text while reserving SQL `NULL` for JVM `null` or Scala's `NullParam`.

## Why `where(...)` rejects Gatling EL and names are validated

Interpolating session values (`#{...}`) directly into SQL text (`where("email = '#{email}'")` or unvalidated feeder-supplied table names) turns feeder data into SQL syntax. Even in a load test, malformed feeder strings cause syntax errors or unpredictable query plans that distort latency measurements.

- Parameterized `where(clause, params)` binds dynamic values via `?` placeholders so feeder values can match rows without altering SQL structure.
- `SqlIdentifier` validates table, column, and procedure names against a strict allowlist before SQL assembly, forbidding `{`, `}`, and NUL even inside quoted identifiers so derived `{column}` placeholders cannot be broken prematurely.

## Why Gatling KO reports omit raw driver messages

Database drivers frequently echo bound column values or failing input rows inside `SQLException` messages (such as unique-constraint violations echoing an email address or token). Because Gatling HTML reports and `simulation.log` are commonly shared as CI artifacts, copying raw driver prose into `KO` messages leaks feeder data.

Rebuilding `KO` messages from structured fields (`ClassName [SQLState=…, code=…]`) keeps failure categories actionable in reports while reserving full raw driver text for opt-in local `DEBUG` logging on `ActionBase`.

For exact rules and migration details, see [Checks, Results, and Diagnostics Reference](../reference/checks-and-results.md) and [Compatibility, Dependencies, and Behavior Changes Reference](../reference/compatibility-and-versions.md).
