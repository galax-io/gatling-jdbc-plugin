# About the architecture

Why does a Gatling JDBC plugin need its own thread pool, a protocol-level connection pool, and explicit result detachment instead of calling JDBC directly from virtual-user threads?

```mermaid
C4Context
  title System Context — gatling-jdbc-plugin
  Person(engineer, "Performance Engineer", "Authors and runs Scala, Java, or Kotlin load-test simulations")
  System_Ext(gatling, "Gatling Core", "Non-blocking virtual-user actor engine, session state, and stats reporting")
  System(plugin, "gatling-jdbc-plugin", "Gatling JDBC protocol plugin with dedicated blocking executor and HikariCP pool")
  System_Ext(db, "Target JDBC Database", "Relational database accessed through a vendor JDBC driver")
  Rel(engineer, gatling, "Runs load-test simulation in")
  Rel(gatling, plugin, "Dispatches JDBC actions to")
  Rel(plugin, db, "Executes pooled SQL against", "JDBC")
```

## Bridging Gatling's event loop and blocking JDBC

Gatling runs thousands of virtual users concurrently on a small non-blocking actor/event-loop system. Standard JDBC drivers, by contrast, are synchronous and blocking: a `Connection`, `Statement`, or `ResultSet` call parks the calling OS thread until the database responds over the network.

Calling JDBC directly on Gatling's dispatcher threads would stall unrelated virtual users, timers, and stats reporting whenever a query waits on a lock or network round-trip. At the same time, spawning unbounded threads per request would exhaust memory and overwhelm the database under load.

To isolate blocking I/O without unbounded thread growth, `JdbcProtocol` pairs two bounded resources:

1. A `HikariDataSource` connection pool sizing active database connections (`maximumPoolSize`).
2. A dedicated fixed daemon thread pool (`blockingPool`, sized by `blockingPoolSize`, defaulting to `maximumPoolSize`) through which `JDBCClient` runs every SQL operation inside a Scala `Future`.

Virtual-user execution remains asynchronous from Gatling's perspective: an action submits work to `blockingPool` and returns immediately, resuming the virtual user via `next ! session` only when the database callback completes.

## Layered DSL and shared execution core

The plugin separates user-facing builders from database execution:

- **Scala DSL (`org.galaxio.gatling.jdbc`)** and **Java/Kotlin facade (`org.galaxio.gatling.javaapi`)** provide language-idiomatic builders. Rather than reimplementing database logic in Java, the `javaapi` facade delegates to the Scala builders while preserving JVM parameter types (`Integer`, `Long`, `UUID`, `LocalDateTime`, `null`) through `Utils.getSeq`.
- **Action layer (`ActionBase` and action classes)** resolves Gatling EL expressions from the virtual user's `Session`, validates SQL identifiers, starts the request clock, and handles `OK`/`KO` reporting and session continuation.
- **Database layer (`JDBCClient` and helpers)** manages placeholder interpolation (`{name}` to `?`), statement preparation, `queryTimeout` configuration, transaction scoping for batches and discard drains, LOB detachment (`Blob`, `Clob`, `SQLXML`, `Array`) while the `ResultSet` is open, and deterministic resource closing via `Using.Manager`.

Detaching LOB and array values inside `JDBCClient` before closing the `ResultSet` is deliberate: JDBC locators become invalid as soon as their statement or connection returns to HikariCP, whereas Gatling checks and downstream `.exec(...)` steps inspect session data after the database call has already completed and released its connection.

For exact builder signatures and lifecycle settings, see the [Protocol and Pool Configuration Reference](../reference/protocol.md) and [Checks, Results, and Diagnostics Reference](../reference/checks-and-results.md).
