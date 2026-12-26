# How to size the pool, set timeouts, and triage database failures safely

Use this guide when tuning pool concurrency, guarding against slow queries, passing custom HikariCP settings, or diagnosing `KO` database errors.

## Size `maximumPoolSize` and `blockingPoolSize`

JDBC operations block while waiting on the database. Match `blockingPoolSize` to your target concurrent database calls so blocking threads neither starve nor over-subscribe the pool:

- **Default behavior**: `blockingPoolSize` defaults to `maximumPoolSize` (`10` if unset).
- **If you increase `maximumPoolSize`**, either omit `blockingPoolSize` (so it scales to match) or set `blockingPoolSize` explicitly:

```scala
val dbConf = DB
  .url("jdbc:postgresql://localhost:5432/test")
  .username("loadtest")
  .password("secret")
  .maximumPoolSize(32)
  .minimumIdleConnections(16)
  .blockingPoolSize(32)
  .connectionTimeout(15.seconds)
  .queryTimeout(10.seconds)
```

In Java/Kotlin, pass `java.time.Duration` values and finish with `.protocolBuilder()`.

## Guard against slow statements with `queryTimeout`

- **To abort slow statements** across `query`, `queryP`, `insertInto`, `batch`, `call`, `rawCall`, and `rawSql`, configure `.queryTimeout(...)` (passed to the JDBC driver; whether a hung query is really interrupted depends on the driver).
- **Sub-second timeouts**: Values greater than `Duration.Zero` and under `1` second are rounded up to `1` second by the plugin (JDBC `Statement.setQueryTimeout` takes integer seconds).
- **To disable timeout**: Omit `.queryTimeout(...)` or pass `Duration.Zero`.

## Pass driver-specific options with `hikariConfig`

If you need custom HikariCP settings or JDBC driver `dataSourceProperties`, build a `HikariConfig` and pass it to `DB.hikariConfig(...)` (Scala) or `DB().hikariConfig(...)` (Java/Kotlin):

```scala
import com.zaxxer.hikari.HikariConfig
import scala.concurrent.duration._

val cfg = new HikariConfig()
cfg.setJdbcUrl("jdbc:postgresql://localhost:5432/test")
cfg.setUsername("loadtest")
cfg.setPassword("secret")
cfg.setMaximumPoolSize(32)
cfg.addDataSourceProperty("sslmode", "require")

val dbConf = DB
  .hikariConfig(cfg)
  .queryTimeout(30.seconds) // a negative value throws IllegalArgumentException; Duration.Zero means no timeout
  .blockingPoolSize(8)      // independent of cfg.setMaximumPoolSize; defaults to the Hikari maximum
```

In Java and Kotlin the same two methods take a `java.time.Duration` and an `int`: `DB().hikariConfig(cfg).queryTimeout(Duration.ofSeconds(30)).blockingPoolSize(8)`.

- **Keep `autoCommit` enabled (`true`, the HikariCP default)**: Setting `cfg.setAutoCommit(false)` fails simulation startup with `IllegalArgumentException`.
- **Keep credentials out of the JDBC URL**: Pass credentials with `setUsername`/`setPassword` instead of embedding them in the URL, and avoid enabling `DEBUG` logging for `com.zaxxer.hikari` in shared runs if custom properties carry secrets (`sslpassword`, `token`, `apikey`, etc.).

## Enable `DEBUG` logging to inspect raw SQL errors

Gatling stats and HTML reports record only structured, value-free error messages (such as `java.sql.SQLException [SQLState=23505, code=0]`) so feeder values do not leak into shared artifacts.

To see the full raw driver exception, SQL message, and stack trace while debugging locally, add the `ActionBase` logger at `DEBUG` in `src/test/resources/logback.xml`:

```xml
<logger name="org.galaxio.gatling.jdbc.actions.ActionBase" level="DEBUG"/>
```

Remove or raise the level back to `ERROR`/`WARN` before running shared load tests with production-like or sensitive feeder data.

See [Protocol and Pool Configuration Reference](../reference/protocol.md) and [Checks, Results, and Diagnostics Reference](../reference/checks-and-results.md) for all defaults and KO message rules.
