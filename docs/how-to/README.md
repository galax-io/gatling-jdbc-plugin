# How-to Guides

Practical, goal-oriented guides for engineers building, tuning, and debugging Gatling JDBC load tests. Each guide assumes familiarity with Gatling simulations and focuses on one real-world task; follow the linked reference pages for complete option tables.

## Querying, batching, and stored procedures

Use these guides when writing scenario actions for reading rows, mutating data atomically, or calling database procedures:

- [How to query data safely and assert results under load](run-parameterized-queries-and-checks.md) — Bind session parameters with `queryP`, choose between check materialization and discard streaming, avoid duplicate column-label errors, and enforce `maxRows`.
- [How to group multi-step writes into atomic database transactions](use-batch-and-transactions.md) — Combine inserts and updates in `batch(...)`, bind dynamic `WHERE` values safely, minimize prepared-statement groups, and structure `rawSql` transaction blocks.
- [How to execute stored procedures and functions and pass OUT parameters downstream](call-stored-procedures.md) — Bind `IN` arguments in a fixed order, register `OUT` parameter SQL types, call functions and custom call texts with `rawCall`, and read returned values from the Gatling session.

## Pool tuning and failure triage

Use this guide when configuring throughput concurrency or investigating failed requests:

- [How to size the pool, set timeouts, and triage database failures safely](configure-pool-and-debug-logging.md) — Align `maximumPoolSize` and `blockingPoolSize`, set `queryTimeout`, supply custom `HikariConfig` properties, and enable local `DEBUG` diagnostics on `ActionBase`.
