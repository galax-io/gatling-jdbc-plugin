# About JDBC response time measurement

When a Gatling report displays response times for a JDBC request, what work is actually inside that interval — and what is deliberately excluded?

## The measured window

Every JDBC action (`query`/`queryP`, `insertInto`, `batch`, `call`, `rawCall`, and `rawSql`) records timestamps using Gatling's core clock. Across all six actions, the timing boundaries are placed around the asynchronous database call rather than around the entire action execution method.

Specifically, the plugin captures the start timestamp **after** session expression resolution and validation succeed, right before dispatching work to the blocking database executor. It captures the end timestamp inside the completion callback, once the database operation finishes and all JDBC resources for that call are closed.

Consequently, a normal `OK` or database-error `KO` response time measures the sum of:

1. **Executor queue wait** — Any time spent waiting for a free thread in the fixed blocking thread pool if all `blockingPoolSize` threads are currently occupied.
2. **Pool acquisition (`HikariDataSource.getConnection`)** — Waiting for an idle database connection (bounded by `connectionTimeout`) or opening a new physical connection if the pool is growing.
3. **Placeholder interpolation and statement preparation** — Rewriting `{name}` placeholders to `?`, binding parameters, and preparing/calling the JDBC statement (and for `batch` and no-check queries, toggling `autoCommit` for the scoped transaction).
4. **Database execution and network round-trips** — Server query execution, stored procedure execution, or batch execution (`stmt.executeBatch()` + `conn.commit()`).
5. **Result handling on the worker thread** — For queries **with checks**, reading rows, validating unique column labels, detaching LOBs/arrays, and enforcing `maxRows`. For queries **without checks**, draining the `ResultSet` in a streaming read transaction (still validating column labels and `maxRows` without retaining rows) and committing it.
6. **Resource cleanup** — Closing the `ResultSet`, `Statement`, and `Connection` (returning the connection to HikariCP, or rolling back and evicting the connection on rollback failure for `batch` and queries without checks).

## What is excluded from response time

Two pieces of work happen outside the measured response-time interval:

- **Gatling EL resolution and identifier validation**: Resolving `requestName`, `sql`, `params`, `values`, and validating `SqlIdentifier` rules happen before the start timestamp is captured. That keeps in-memory Scala/Java expression overhead out of database latency measurements. (For `rawCall`, call-syntax checks — `UnnamedReturnValueException`, unclosed `{` placeholders, and IN/OUT parameter mismatches — execute inside the timed database task before a connection is acquired, producing a timed `KO` rather than a pre-clock failure.)
- **Check evaluation**: When a checked query succeeds, the end timestamp is captured **before** evaluating `.check(...)` over the materialized row list. A heavy user `simpleCheck` predicate or check exception does not inflate the reported response time of its own request, but it can delay other requests: see [How slow checks delay other requests](#how-slow-checks-delay-other-requests).

## Failure and crash timing

- **Database, timeout, or check failure**: If execution fails inside the database task (including `queryTimeout` expiration, `SQLException`, `MaxRowsExceededException`, `DuplicateColumnLabelException`, or `rawCall` call-syntax checks such as `UnnamedReturnValueException`, unclosed `{`, or IN/OUT mismatches), the end timestamp is captured when the failure callback runs, so the reported `KO` latency reflects how long the task waited before failing (for `rawCall` syntax checks, this includes executor queue wait even though no connection is taken). When a check fails or throws, the end timestamp was already captured when the rows arrived from the database.
- **Session validation crash**: If resolving Gatling EL fails or a table/column/procedure name violates `SqlIdentifier`, no database task is submitted. The action logs a request crash and reports `KO` with identical start and end timestamps (zero database duration). (By contrast, `rawCall` call-syntax checks run inside the timed task and produce a timed `KO`.)

## Why pool queueing affects reported latency

Because the start timestamp is captured before the task begins on the blocking executor, saturation in either `blockingPoolSize` or `maximumPoolSize` surfaces directly in Gatling's response-time percentiles. In a load test, this is usually desirable: pool contention is part of the client-perceived database wait time, and keeping `blockingPoolSize` aligned with `maximumPoolSize` avoids masking pool exhaustion behind an oversized executor queue or starving connections behind an undersized thread pool.

This also gives a way to read a report. If response times grow while the load on the database and its own query times stay the same, the likely cause is saturation of the plugin's pool: requests spend the extra time waiting for a thread or a connection, not in the database.

## How slow checks delay other requests

Checks run on the same blocking thread that executed the query, after the connection has gone back to HikariCP. The thread takes no new work until they finish. While other threads are free, this goes unnoticed. Once all `blockingPoolSize` threads are busy, queued requests also wait for the checks ahead of them, and that wait is part of their response time.

For example, with a single blocking thread, a one-second check adds nothing to its own request, but a request queued behind it reports about one second more. Expensive predicates can therefore look like a slow database, even though each check is outside the window of the request it belongs to.

For tuning `blockingPoolSize`, `maximumPoolSize`, and `queryTimeout`, see [How to size the pool, set timeouts, and triage database failures safely](../how-to/configure-pool-and-debug-logging.md).
