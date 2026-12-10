# About JDBC response time measurement

When a Gatling report displays response times for a JDBC request, what work is actually inside that interval — and what is deliberately excluded?

## The measured window

Every JDBC action (`DBQueryAction`, `DBInsertAction`, `DBBatchAction`, `DBCallAction`, and `DBRawQueryAction`) records timestamps using Gatling's core clock (`ctx.coreComponents.clock.nowMillis`). Across all five actions, the timing boundaries are placed around the asynchronous `JDBCClient` invocation rather than around the entire `Action.execute(session)` method.

Specifically, the plugin captures `startTime` **after** session expression resolution and validation succeed, right before submitting the work to `JDBCClient`. It captures the end timestamp (`received`) inside the `JDBCClient` completion callback, once the database operation finishes and all JDBC resources for that call are closed.

Consequently, a normal `OK` or database-error `KO` response time measures the sum of:

1. **Executor queue wait (`blockingPool`)** — Any time spent waiting for a free thread in the fixed `blockingPool` if all `blockingPoolSize` threads are currently occupied.
2. **Pool acquisition (`HikariDataSource.getConnection`)** — Waiting for an idle database connection (bounded by `connectionTimeout`) or opening a new physical connection if the pool is growing.
3. **Placeholder interpolation and statement preparation** — Rewriting `{name}` placeholders to `?`, binding parameters, and preparing/calling the JDBC statement (and for `batch` and no-check queries, toggling `autoCommit` for the scoped transaction).
4. **Database execution and network round-trips** — Server query execution, stored procedure execution, or batch execution (`stmt.executeBatch()` + `conn.commit()`).
5. **Result handling on the worker thread** — For queries **with checks**, reading rows, validating unique column labels, detaching LOBs/arrays, and enforcing `maxRows`. For queries **without checks**, draining the `ResultSet` with `executeSelectDiscard` (still validating column labels and `maxRows` without retaining rows) and committing the read transaction.
6. **Resource cleanup (`Using.Manager`)** — Closing the `ResultSet`, `Statement`, and `Connection` (returning the connection to HikariCP, or rolling back and evicting on batch rollback failure).

## What is excluded from response time

Two pieces of work happen outside the `[startTime, received]` interval:

- **Gatling EL resolution and identifier validation**: Resolving `requestName`, `sql`, `params`, `values`, and validating `SqlIdentifier` rules happen before `startTime` is captured. That keeps in-memory Scala/Java expression overhead out of database latency measurements.
- **Check evaluation (`DBQueryAction`)**: When `executeSelect` succeeds, `DBQueryAction` captures `received = now` **before** running `Check.check(...)` over the materialized row list. A heavy user `simpleCheck` predicate or check exception does not inflate the reported database response time.

## Failure and crash timing

- **Database, timeout, or check failure**: If `JDBCClient` fails (including `queryTimeout` expiration, `SQLException`, `MaxRowsExceededException`, or `DuplicateColumnLabelException`), `reportError` captures `now` when the failure callback runs, so the reported `KO` latency reflects how long the system waited before failing. When a check fails or throws, `received` was already captured when the rows arrived from the database.
- **Session validation crash (`crashOnFailure`)**: If resolving Gatling EL fails or a table/column/procedure name violates `SqlIdentifier`, no `JDBCClient` call is submitted. The action logs a request crash and reports `KO` with `sent = now` and `received = now` (zero database duration).

## Why pool queueing affects reported latency

Because `startTime` is captured before `Future { ... }` begins on `blockingPool`, saturation in either `blockingPoolSize` or `maximumPoolSize` surfaces directly in Gatling's response-time percentiles. In a load test, this is usually desirable: pool contention is part of the client-perceived database wait time, and keeping `blockingPoolSize` aligned with `maximumPoolSize` avoids masking pool exhaustion behind an oversized executor queue or starving connections behind an undersized thread pool.

For tuning `blockingPoolSize`, `maximumPoolSize`, and `queryTimeout`, see [How to size the pool, set timeouts, and triage database failures safely](../how-to/configure-pool-and-debug-logging.md).
