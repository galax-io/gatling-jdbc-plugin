# Explanation

Understanding-oriented discussions of how `gatling-jdbc-plugin` works under load and why its runtime constraints and API rules were designed this way.

## Runtime architecture and timing

Explore how the plugin isolates blocking JDBC calls from Gatling's non-blocking engine and what timestamps define reported latency:

- [About the architecture](architecture.md) — System context and layering across the Scala/Java/Kotlin DSLs, action dispatcher, dedicated blocking executor, and HikariCP pool.
- [About JDBC response time measurement](response-time-measurement.md) — Exact boundaries of `startTime` and `received`, why pool wait and result handling are inside the window, and why EL resolution and checks are outside it.

## Transactions, concurrency, and safety trade-offs

Explore why certain configurations and legacy behaviors are restricted to prevent silent data corruption or data leaks:

- [About connection pooling, transactions, and safety design](pool-transactions-and-concurrency.md) — Why `autoCommit=false` is rejected at startup, why batch preserves order with adjacent-only grouping, why Java `check(...)` is immutable, and why `"NULL"` sentinels, EL-in-`where`, and raw driver `KO` text were removed.
