# Compatibility, Dependencies, and Behavior Changes Reference

Runtime compatibility, dependency baseline, and documented behavior changes for `gatling-jdbc-plugin`.

## Toolchain and dependency baseline

| Component | Version / requirement |
|---|---|
| `gatling-jdbc-plugin` | `org.galaxio %% gatling-jdbc-plugin` (`1.x` series) |
| Gatling (`gatling-core`, `gatling-core-java`) | `3.13.5` (`3.13.x`, `provided` scope) |
| Scala | `2.13.18` (`2.13`) |
| Java (JDK) | `17+` |
| HikariCP | `7.1.0` (excludes `slf4j-api`) |

### Verified JDBC driver versions (not bundled at runtime)

| Driver | Artifact | Version |
|---|---|---|
| H2 | `com.h2database:h2` | `2.5.252` |
| PostgreSQL JDBC | `org.postgresql:postgresql` | `42.7.14` |

> The plugin does not bundle vendor JDBC drivers. Add your target database driver to your load-test project dependencies.

## Documented behavior changes by release

### Next release (after 1.8.0)

- **1.x API deprecated**: the Scala `Predef` / `JdbcDsl`, `allResults`, `allRecordsCheck`, the single-pool connection builder (`JdbcProtocolBuilderConnectionSettingsStep`) and the whole `org.galaxio.gatling.javaapi` facade (`forRemoval`; `JdbcDsl` carries the mark on its methods) are marked deprecated (since `1.9.0`), ahead of their replacement in 2.0.0. 2.0.0 is not released, so there is nothing to migrate to yet and the 1.x API keeps working. Builds that fail on warnings: see [Deprecations](../../README.md#deprecations-in-the-next-release-190).

### Since 1.8.0

- **Typed parameters**: `BigDecimal`, `java.sql.Timestamp`, `java.sql.Date` and `java.sql.Time` are bound with their own JDBC setters instead of as text, and `UUID` is bound with `setObject` on prepared statements too. A query that compares such a value with a character column needs the text binding, as PostgreSQL has no `varchar = uuid` operator: pass the value as a string (`uuid.toString`).
- **`rawCall`**: `jdbc(name).rawCall(text)` in Scala, Java and Kotlin executes a call written by the user, including the JDBC escape forms `{call f(…)}` and `{ {r} = call f(…) }`; `{name}` placeholders are bound by name. On PostgreSQL this is how a function with OUT parameters is called.
- **Settings after `hikariConfig`**: `queryTimeout` and `blockingPoolSize` can be chained after `DB.hikariConfig(cfg)` (`DB().hikariConfig(cfg)` in Java and Kotlin).
- **Ordered Java call chain**: `call(...).param(name, value)` and `.outParam(name, type)`; the Java overloads `params(Map)` and `outParams(Map)` of `call` are deprecated, because `Map.of` keeps no order. Builds that fail on deprecation warnings (`-Werror`) need the new methods.
- **`call` with OUT parameters only**: the generated text no longer starts the argument list with a comma (`CALL p (o =>{o})` instead of `CALL p (, o =>{o})`, which PostgreSQL rejected).

### Since 1.6.0

- **`all()` in the Java batch update**: `update(table).set(...).all()` updates every row from Java and Kotlin, as `.all` does in Scala.
- **Unbound placeholder**: a `{name}` without a value, in a statement that has other parameters, fails with `IllegalArgumentException` naming the placeholder. The report shows the exception class; the name is in the `DEBUG` log of `org.galaxio.gatling.jdbc.actions.ActionBase`.
- **Braces in literals and comments**: `{...}` inside a string literal, a quoted identifier or a SQL comment is not read as a placeholder.

### Since 1.5.0

- **Literal `"NULL"` string binding (#93)**: `SQL.withParamsMap` maps the four-character string `"NULL"` to `StrParam("NULL")`, not `NullParam`. SQL `NULL` is produced only by JVM `null` (Java/Kotlin maps) or explicit `NullParam` (Scala `SQL.withParams` / `withParamsMap`).
- **Batch `where(...)` EL rejection and parameterized `where` (#125)**:
  - `BatchUpdateValuesStepAction.where(String)` throws `IllegalArgumentException` at scenario-build time if the string contains `#{`.
  - `where(whereClause, params)` binds `{name}` placeholders as prepared-statement parameters (`BatchParameterizedUpdateAction`).
  - Scala retains `@deprecated(..., "1.5.0") def where(whereExpression: Expression[String])` as an explicit escape hatch; the Java facade has only the `String` and `(String, Map)` overloads.
- **Procedure name validation (#90)**: `call(...)` validates the resolved procedure name with `SqlIdentifier.validate` before assembling `CALL ...`.
- **Structured KO messages (#126)**: Gatling stats/reports receive value-free structured messages (`ClassName [SQLState=…, code=…]`, max 512 chars). Full driver exceptions are logged only at `DEBUG` on `org.galaxio.gatling.jdbc.actions.ActionBase`.
- **Credential redaction and secret warnings (#91, #92)**: `JdbcProtocolBuilderConnectionSettingsStep.toString` masks `password` and URL credentials; `JdbcProtocol` logs startup warnings for URL-embedded credentials and secret-like `dataSourceProperties` names.

### Since 1.4.0

- **Bounded query retrieval and discard path (#86)**: Queries without checks stream and drain the `ResultSet` without retaining rows. `QueryActionBuilder.maxRows(n)` caps row count on both check and discard paths and fails with `MaxRowsExceededException` when exceeded.
- **Column label keying and duplicate check (#122, #123)**: Result maps are keyed by `ResultSetMetaData.getColumnLabel` (verbatim case). Duplicate column labels throw `DuplicateColumnLabelException` before row mapping on all query paths.
- **LOB and Array detachment (#87)**: `Blob`, `Clob`/`NClob`, `SQLXML`, and `Array` values are materialized and their locators freed before closing the `ResultSet`.
- **`autoCommit=false` rejection (#88)**: `JdbcProtocol` rejects `HikariConfig` with `isAutoCommit == false` at initialization.
- **Batch primary failure preservation (#84)**: Rollback/cleanup exceptions are attached via `Throwable.addSuppressed` onto the primary failure; a connection whose rollback fails is evicted from the pool instead of restoring `autoCommit = true`.
- **SQL identifier validation (#124)**: `insertInto(...)` and `batch(...)` validate table and static column names via `SqlIdentifier.validate`.

### Since 1.3.0

- **Immutable Java `QueryActionBuilder.check(...)` (#80)**: `check(...)` returns a new `QueryActionBuilder` instance without mutating the receiver.
- **Chained Scala `.check(...)` appends (#79)**: Repeated `.check(...)` calls append checks in declaration order instead of replacing prior checks.
- **Batch execution order (#82)**: Operations execute in declared order; only adjacent statements with identical SQL text share a prepared statement batch.
- **VU continuation guarantees (#77, #78)**: Unresolved `requestName` EL and exceptions thrown inside checks report `KO` and invoke `next` exactly once.
