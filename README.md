# Gatling JDBC Plugin

[![CI](https://github.com/galax-io/gatling-jdbc-plugin/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/galax-io/gatling-jdbc-plugin/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/org.galaxio/gatling-jdbc-plugin_2.13.svg?color=success)](https://search.maven.org/search?q=org.galaxio.gatling-jdbc-plugin)
[![codecov](https://codecov.io/github/galax-io/gatling-jdbc-plugin/coverage.svg?branch=main)](https://codecov.io/github/galaxio/gatling-jdbc-plugin?branch=main)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)
[![Scala Steward badge](https://img.shields.io/badge/Scala_Steward-helping-blue.svg?style=flat&logo=data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAA4AAAAQCAMAAAARSr4IAAAAVFBMVEUAAACHjojlOy5NWlrKzcYRKjGFjIbp293YycuLa3pYY2LSqql4f3pCUFTgSjNodYRmcXUsPD/NTTbjRS+2jomhgnzNc223cGvZS0HaSD0XLjbaSjElhIr+AAAAAXRSTlMAQObYZgAAAHlJREFUCNdNyosOwyAIhWHAQS1Vt7a77/3fcxxdmv0xwmckutAR1nkm4ggbyEcg/wWmlGLDAA3oL50xi6fk5ffZ3E2E3QfZDCcCN2YtbEWZt+Drc6u6rlqv7Uk0LdKqqr5rk2UCRXOk0vmQKGfc94nOJyQjouF9H/wCc9gECEYfONoAAAAASUVORK5CYII=)](https://scala-steward.org)

JDBC protocol plugin for [Gatling](https://gatling.io/) load testing. Execute parameterized SQL queries, inserts, updates, atomic batches, raw SQL, and stored procedures and functions against any JDBC-compatible database with HikariCP connection pooling, a dedicated blocking thread pool, and result checks across Scala, Java, and Kotlin.

## Documentation

Full documentation lives in [docs/](docs/README.md) following the Diátaxis structure:

- **[Tutorials](docs/tutorials/README.md)** — Guided, step-by-step lessons to run your first JDBC load test in Scala, Java, or Kotlin.
- **[How-to Guides](docs/how-to/README.md)** — Goal-oriented recipes for parameterized queries, result checks, atomic batches, stored procedures and functions, pool tuning, and debug logging.
- **[Reference](docs/reference/README.md)** — Complete API signatures, pool configuration defaults, check and result-mapping contracts, diagnostics, and release behavior changes.
- **[Explanation](docs/explanation/README.md)** — Architectural overview, what JDBC response time measures, and the rationale behind pooling, transaction, and safety constraints.

## Compatibility

| Plugin Version | Gatling | Scala | Java | HikariCP |
|---|---|---|---|---|
| `1.x` (`main`) | `3.13.5` (`3.13.x`) | `2.13.18` (`2.13`) | `17+` | `7.1.0` |
| `0.20.x` | `3.13.x` | `2.13` | `17+` | — |

> **Branch strategy:** `main` targets Gatling `3.13.x` and Java 17+. See [Compatibility, Dependencies, and Behavior Changes Reference](docs/reference/compatibility-and-versions.md).

## Deprecations in the next release (1.9.0)

The 1.x API will be replaced in 2.0.0, and 1.9.0 (not released yet) marks it as deprecated: the Scala `Predef` /
`JdbcDsl`, `allResults`, `allRecordsCheck`, the single-pool connection builder, and the whole
`org.galaxio.gatling.javaapi` facade (marked for removal). 2.0.0 is not released yet, so there is nothing to migrate to
now: the 1.x API keeps working.

If your build fails on warnings, silence these until you move to 2.0.0:

- Scala: `scalacOptions += "-Wconf:cat=deprecation&origin=org\\.galaxio\\.gatling\\..*:s"`
- Java: pass `-Xlint:-removal` to `javac`; it silences every removal warning of the build. `@SuppressWarnings("removal")`
  on the class is not enough: it does not cover the `import static ...JdbcDsl.*` line.
- Kotlin: `@file:Suppress("DEPRECATION")`

## Installation

### Scala (sbt)

```scala
libraryDependencies += "org.galaxio" %% "gatling-jdbc-plugin" % "<version>" % Test
```

### Java / Kotlin (Gradle Kotlin DSL)

```kotlin
gatling("org.galaxio:gatling-jdbc-plugin_2.13:<version>")
```

### Maven

```xml
<dependency>
  <groupId>org.galaxio</groupId>
  <artifactId>gatling-jdbc-plugin_2.13</artifactId>
  <version>${version}</version>
  <scope>test</scope>
</dependency>
```

### Database Driver Dependencies

This plugin does **not** bundle vendor JDBC drivers. Add your database driver dependency alongside the plugin (for example, PostgreSQL `42.7.14` or H2 `2.5.252`):

```scala
// sbt (PostgreSQL)
libraryDependencies += "org.postgresql" % "postgresql" % "42.7.14" % Test
```

```kotlin
// Gradle Kotlin DSL (PostgreSQL)
gatling("org.postgresql:postgresql:42.7.14")
```

## Quick Start

### Scala

```scala
import io.gatling.core.Predef._
import org.galaxio.gatling.jdbc.Predef._

class JdbcSimulation extends Simulation {
  val dbConf = DB
    .url("jdbc:postgresql://localhost:5432/test")
    .username("test")
    .password("test")
    .maximumPoolSize(10)
    .protocolBuilder

  val scn = scenario("JDBC Query")
    .exec(
      jdbc("select users")
        .queryP("SELECT id, name FROM users WHERE id = {id}")
        .params("id" -> "#{userId}")
        .check(simpleCheck(_.nonEmpty))
    )

  setUp(scn.inject(atOnceUsers(1))).protocols(dbConf)
}
```

### Java

```java
import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Simulation;
import org.galaxio.gatling.javaapi.check.simpleCheckType;
import org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilder;

import java.util.Map;

import static io.gatling.javaapi.core.CoreDsl.*;
import static org.galaxio.gatling.javaapi.JdbcDsl.*;

public class JdbcSimulation extends Simulation {
  JdbcProtocolBuilder dbConf = DB()
      .url("jdbc:postgresql://localhost:5432/test")
      .username("test")
      .password("test")
      .maximumPoolSize(10)
      .protocolBuilder();

  ScenarioBuilder scn = scenario("JDBC Query")
      .exec(
          jdbc("select users")
              .queryP("SELECT id, name FROM users WHERE id = {id}")
              .params(Map.of("id", "#{userId}"))
              .check(simpleCheck(simpleCheckType.NonEmpty))
      );

  { setUp(scn.injectOpen(atOnceUsers(1))).protocols(dbConf); }
}
```

### Kotlin

```kotlin
import io.gatling.javaapi.core.CoreDsl.*
import io.gatling.javaapi.core.Simulation
import org.galaxio.gatling.javaapi.JdbcDsl.*
import org.galaxio.gatling.javaapi.check.simpleCheckType

class JdbcSimulation : Simulation() {
  val dbConf = DB()
      .url("jdbc:postgresql://localhost:5432/test")
      .username("test")
      .password("test")
      .maximumPoolSize(10)
      .protocolBuilder()

  val scn = scenario("JDBC Query")
      .exec(
          jdbc("select users")
              .queryP("SELECT id, name FROM users WHERE id = {id}")
              .params(mapOf("id" to "#{userId}"))
              .check(simpleCheck(simpleCheckType.NonEmpty))
      )

  init { setUp(scn.injectOpen(atOnceUsers(1))).protocols(dbConf) }
}
```

## How JDBC Response Time Is Measured

Each JDBC action starts the Gatling clock **after** session EL resolution and identifier validation succeed, right before dispatching work to the blocking database executor, and captures the end timestamp inside the completion callback after the database call finishes and JDBC resources are closed:

- **Included**: blocking thread-pool queue wait, HikariCP `getConnection` acquisition, placeholder interpolation and statement preparation, database execution, `ResultSet` reading/draining (`maxRows` enforcement and LOB detachment), and connection/statement cleanup.
- **Excluded**: Gatling EL resolution (`#{...}`), SQL identifier validation, and `.check(...)` predicate evaluation on materialized rows (the end timestamp is recorded before checks run). For `rawCall`, call-syntax checks (`UnnamedReturnValueException`, unclosed `{`, and IN/OUT parameter mismatches) run inside the timed database task before acquiring a connection, producing a timed `KO` rather than a pre-clock failure.

If response times grow while the load on the database stays the same, suspect a saturated plugin pool: requests are waiting for a free thread or connection. Checks run on the same threads, so a slow check is not counted in its own request but can delay the requests queued behind it.

See [About JDBC response time measurement](docs/explanation/response-time-measurement.md) for the full breakdown, including error and crash timing.

## Key Release Notes (`1.3.0` – `1.8.0`)

- **1.8.0**: `BigDecimal`, `java.sql.Timestamp`, `java.sql.Date`, and `java.sql.Time` bind with their dedicated JDBC setters and `UUID` binds with `setObject` on prepared statements too (pass a string when comparing with a character column); `rawCall` runs user-authored call text (including JDBC escape forms) with named `{name}` placeholders; `queryTimeout` and `blockingPoolSize` chain after `hikariConfig`; Java `call` adds ordered `.param(...)` / `.outParam(...)` (deprecating `params(Map)` / `outParams(Map)`); `call` with OUT parameters only no longer emits a leading comma.
- **1.6.0**: `update(table).set(...).all()` added to the Java/Kotlin batch API; unbound `{name}` placeholders fail with `IllegalArgumentException` naming the placeholder (visible in `DEBUG` on `org.galaxio.gatling.jdbc.actions.ActionBase`); `{...}` inside string literals, quoted identifiers, and SQL comments are not parsed as placeholders.
- **1.5.0**: Literal `"NULL"` strings are bound as text (`NullParam` / JVM `null` produce SQL `NULL`); `where(String)` rejects `#{...}` EL at build time in favor of parameterized `where(clause, params)`; KO messages in reports are structured and value-free (enable `DEBUG` on `org.galaxio.gatling.jdbc.actions.ActionBase` for raw driver prose); `toString` masks `password` and URL credentials, and startup warnings flag URL-embedded credentials and secret-like `dataSourceProperties` names.
- **1.4.0**: No-check queries stream and discard rows; `QueryActionBuilder.maxRows(n)` caps rows; result maps use `getColumnLabel` and fail on duplicate labels; `Blob`/`Clob`/`SQLXML`/`Array` values are detached; `autoCommit=false` is rejected at startup.
- **1.3.0**: Java `QueryActionBuilder.check(...)` returns a new immutable builder; `batch(...)` preserves declared order and groups only adjacent identical SQL statements.

See [Compatibility, Dependencies, and Behavior Changes Reference](docs/reference/compatibility-and-versions.md) and the [GitHub Releases](https://github.com/galax-io/gatling-jdbc-plugin/releases) for details.

## Examples

- [Scala](src/test/scala/org/galaxio/performance/jdbc/test)
- [Java](src/test/java/org/galaxio/performance/jdbc/test)
- [Kotlin](src/test/kotlin/org/galaxio/performance/jdbc/test)

## Contributing

```bash
# Check formatting
sbt scalafmtCheckAll scalafmtSbtCheck

# Format code
sbt scalafmtAll scalafmtSbt

# Compile
sbt clean compile

# Run all tests (PostgreSQL integration tests require Docker)
sbt test
```

## License

Apache License 2.0. See [LICENSE](LICENSE) for details.
