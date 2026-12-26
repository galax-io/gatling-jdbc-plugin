# Protocol and Pool Configuration Reference

Reference for configuring the Gatling JDBC protocol (`org.galaxio.gatling.jdbc.protocol` and `org.galaxio.gatling.javaapi.protocol`).

> The next release (1.9.0, not released yet) marks `JdbcProtocolBuilderConnectionSettingsStep` (the single-pool URL builder) and the whole `org.galaxio.gatling.javaapi.protocol` package deprecated (`forRemoval` in Java). `org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilder` is not deprecated. See [behavior changes](compatibility-and-versions.md#next-release-after-180).

## Entry points

### Scala: `DB` (`JdbcProtocolBuilderBase`)

- **Signature**: `def DB: JdbcProtocolBuilderBase.type` (imported from `org.galaxio.gatling.jdbc.Predef._`)
- **Methods**:
  - `def url(url: String): JdbcProtocolBuilderUsernameStep`
  - `def hikariConfig(cfg: HikariConfig): JdbcProtocolBuilder`

### Java / Kotlin: `DB()` (`JdbcProtocolBuilderBase`)

- **Signature**: `public static JdbcProtocolBuilderBase DB()` (imported from `org.galaxio.gatling.javaapi.JdbcDsl`)
- **Methods**:
  - `public JdbcProtocolBuilderUsernameStep url(@Nonnull String url)`
  - `public JdbcProtocolBuilder hikariConfig(HikariConfig cfg)`

### `DB.hikariConfig(cfg)` behavior

- **Parameters**: `cfg: com.zaxxer.hikari.HikariConfig`
- **Defaults**: Sets `blockingPoolSize` to `cfg.getMaximumPoolSize` and `queryTimeout` to `None`.
- **Chain methods**: `queryTimeout(FiniteDuration)` (`java.time.Duration` in Java/Kotlin) and `blockingPoolSize(Int)` (`int` in Java/Kotlin) return the `JdbcProtocolBuilder` and replace the defaults; `blockingPoolSize` does not change `cfg.getMaximumPoolSize`. As on the URL builder, a negative `queryTimeout` throws `IllegalArgumentException`, zero disables the timeout (`setQueryTimeout(0)`), and positive sub-second values round up to `1` second. The timeout is passed to the JDBC driver: whether a hung query is really interrupted depends on the driver.
- **Errors**: Throws `IllegalArgumentException` at protocol initialization if `cfg.isAutoCommit` is `false`.

**Example (Scala):**

```scala
import com.zaxxer.hikari.HikariConfig
import org.galaxio.gatling.jdbc.Predef._
import scala.concurrent.duration._

val hikariConfig = new HikariConfig()
hikariConfig.setJdbcUrl("jdbc:postgresql://localhost:5432/test")
hikariConfig.setUsername("test")
hikariConfig.setPassword("test")
hikariConfig.setMaximumPoolSize(16)

val dbConf = DB.hikariConfig(hikariConfig).queryTimeout(30.seconds).blockingPoolSize(8)
```

## Step-builder chain

The `url(...)` path enforces a fixed sequence of steps before configuration settings:

1. `JdbcProtocolBuilderBase.url(url)` → `JdbcProtocolBuilderUsernameStep`
2. `username(newValue: String)` → `JdbcProtocolBuilderPasswordStep`
3. `password(newValue: String)` → `JdbcProtocolBuilderConnectionSettingsStep`

## `JdbcProtocolBuilderConnectionSettingsStep`

### Settings and defaults

| Method | Scala parameter type | Java/Kotlin parameter type | Default | Constraints / behavior |
|---|---|---|---|---|
| `maximumPoolSize` | `Int` | `int` | `10` | Sets `HikariConfig.setMaximumPoolSize`. |
| `minimumIdleConnections` | `Int` | `int` | `10` | Sets `HikariConfig.setMinimumIdle`. |
| `blockingPoolSize` | `Int` | `int` | Equals `maximumPoolSize` | Fixed thread pool size (`Executors.newFixedThreadPool`) with daemon threads named `jdbc-blocking-<N>`. |
| `connectionTimeout` | `FiniteDuration` | `java.time.Duration` | `1.minute` (60,000 ms) | Converted via `.toMillis` and passed to `HikariConfig.setConnectionTimeout`. |
| `queryTimeout` | `FiniteDuration` | `java.time.Duration` | `None` (unset) | Throws `IllegalArgumentException` if `< Duration.Zero`. Sub-second positive values round up to `1` second. `Duration.Zero` disables the timeout (`setQueryTimeout(0)`). |

### Terminal methods and implicit conversions

- **Scala**: `def protocolBuilder: JdbcProtocolBuilder` (also supplied automatically via `implicit def configStepToProtocolBuilder` and `implicit def jdbcProtocolBuilder2jdbcProtocol` in `JdbcDsl`).
- **Java / Kotlin**: `public JdbcProtocolBuilder protocolBuilder()` — required when passing the protocol to `setUp(...).protocols(...)`.

**Example (Scala):**

```scala
import org.galaxio.gatling.jdbc.Predef._
import scala.concurrent.duration._

val dbConf = DB
  .url("jdbc:postgresql://localhost:5432/test")
  .username("user")
  .password("pass")
  .maximumPoolSize(32)
  .minimumIdleConnections(10)
  .blockingPoolSize(32)
  .connectionTimeout(1.minute)
  .queryTimeout(30.seconds)
```

**Example (Java):**

```java
import java.time.Duration;
import org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilder;
import static org.galaxio.gatling.javaapi.JdbcDsl.*;

JdbcProtocolBuilder dbConf = DB()
    .url("jdbc:postgresql://localhost:5432/test")
    .username("user")
    .password("pass")
    .maximumPoolSize(32)
    .minimumIdleConnections(10)
    .blockingPoolSize(32)
    .connectionTimeout(Duration.ofMinutes(1))
    .queryTimeout(Duration.ofSeconds(30))
    .protocolBuilder();
```

## Runtime components and startup checks

When Gatling initializes `JdbcProtocol`:

1. **Auto-commit guard**: If `hikariConfig.isAutoCommit` is `false`, throws `IllegalArgumentException` before allocating the thread pool or `HikariDataSource`.
2. **Secret property warnings**: Logs a `WARN` on `org.galaxio.gatling.jdbc.protocol.JdbcProtocol` (naming property keys only, never values) if:
   - Any custom `dataSourceProperties` key contains (case-insensitive, `-` and `_` stripped) `password`, `secret`, `token`, `passphrase`, `credential`, or `apikey`.
   - The JDBC URL embeds credentials in authority userinfo (`//user:pass@`), query/property parameters (`?password=`, `&password=`, `;password=`), or Oracle thin syntax (`:user/pass@` or `/user/pass@`).
3. **Credential redaction in `toString`**: `JdbcProtocolBuilderConnectionSettingsStep.toString` renders `password=*****` and masks URL-embedded credentials in `url=...`.
4. **Lifecycle shutdown**: On simulation termination, closes `HikariDataSource`, shuts down the blocking thread pool, and awaits termination for up to `30` seconds.

See [Pool Transactions and Concurrency](../explanation/pool-transactions-and-concurrency.md) for the rationale behind `autoCommit=true` and `blockingPoolSize`.
