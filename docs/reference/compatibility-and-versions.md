# Compatibility, Dependencies, and Behavior Changes Reference

Verified build, dependency, and compatibility baseline from `build.sbt`, `project/Dependencies.scala`, `project/build.properties`, `project/plugins.sbt`, and `.github/workflows/ci.yml`.

## Toolchain and dependency baseline

| Component | Version / requirement | Source |
|---|---|---|
| `gatling-jdbc-plugin` | `org.galaxio %% gatling-jdbc-plugin` (`1.x` series) | `build.sbt`, `publish.sbt` |
| Binary compatibility baseline (MiMa) | `1.5.0` (`mimaPreviousArtifacts`) | `build.sbt` |
| Gatling (`gatling-core`, `gatling-core-java`, `gatling-test-framework`, `gatling-charts-highcharts`) | `3.13.5` (`provided` for core; `it,test` for framework/charts) | `project/Dependencies.scala` |
| Scala | `2.13.18` | `build.sbt`, `publish.sbt` |
| Java (JDK) | `17+` (Temurin 17 in CI) | `.github/workflows/ci.yml`, `README.md` |
| sbt | `2.0.12` | `project/build.properties` |
| HikariCP | `7.1.0` (`exclude("org.slf4j", "slf4j-api")`) | `project/Dependencies.scala` |
| `gatling-sbt` | `4.19.2` | `project/plugins.sbt` |

### Test and example database dependencies (not bundled at runtime)

| Dependency | Artifact | Version | Scope |
|---|---|---|---|
| H2 | `com.h2database:h2` | `2.5.252` | `Test` |
| PostgreSQL JDBC | `org.postgresql:postgresql` | `42.7.14` | `Test` |
| Testcontainers PostgreSQL | `org.testcontainers:postgresql` | `1.21.4` | `Test` |
| ScalaTest | `org.scalatest:scalatest_2.13` | `3.2.20` | `Test` |

> The plugin does not bundle vendor JDBC drivers. Add your target database driver to your load-test project dependencies.

## Documented behavior changes by release

### Next release (after 1.7.0)

- **`rawCall`**: `jdbc(name).rawCall(text)` in Scala, Java and Kotlin executes a call written by the user, including the JDBC escape forms `{call f(…)}` and `{ {r} = call f(…) }`; `{name}` placeholders are bound by name. On PostgreSQL this is how a function with OUT parameters is called.
- **Ordered Java call chain**: `call(...).param(name, value)` and `.outParam(name, type)`; the Java overloads `params(Map)` and `outParams(Map)` of `call` are deprecated, because `Map.of` keeps no order. Builds that fail on deprecation warnings (`-Werror`) need the new methods.
- **`call` with OUT parameters only**: the generated text no longer starts the argument list with a comma (`CALL p (o =>{o})` instead of `CALL p (, o =>{o})`, which PostgreSQL rejected).

### Since 1.5.0

- **Literal `"NULL"` string binding (#93)**: `SQL.withParamsMap` maps the four-character string `"NULL"` to `StrParam("NULL")`, not `NullParam`. SQL `NULL` is produced only by JVM `null` (Java/Kotlin maps) or explicit `NullParam` (Scala `SQL.withParams` / `withParamsMap`).
- **Batch `where(...)` EL rejection and parameterized `where` (#125)**:
  - `BatchUpdateValuesStepAction.where(String)` throws `IllegalArgumentException` at scenario-build time if the string contains `#{`.
  - `where(whereClause, params)` binds `{name}` placeholders as prepared-statement parameters (`BatchParameterizedUpdateAction`).
  - Scala retains `@deprecated(..., "1.5.0") def where(whereExpression: Expression[String])` as an explicit escape hatch; the Java facade has only the `String` and `(String, Map)` overloads.
- **Procedure name validation (#90)**: `DBCallAction` validates the resolved procedure name with `SqlIdentifier.validate` before assembling `CALL ...`.
- **Structured KO messages (#126)**: Gatling stats/reports receive value-free structured messages (`ClassName [SQLState=…, code=…]`, max 512 chars). Full driver exceptions are logged only at `DEBUG` on `org.galaxio.gatling.jdbc.actions.ActionBase`.
- **Credential redaction and secret warnings (#91, #92)**: `JdbcProtocolBuilderConnectionSettingsStep.toString` masks `password` and URL credentials; `JdbcProtocol` logs startup warnings for URL-embedded credentials and secret-like `dataSourceProperties` names.

### Since 1.4.0

- **Bounded query retrieval and discard path (#86)**: Queries without checks execute `executeSelectDiscard` (streaming drain without retaining rows). `QueryActionBuilder.maxRows(n)` caps row count on both check and discard paths and fails with `MaxRowsExceededException` when exceeded.
- **Column label keying and duplicate check (#122, #123)**: Result maps are keyed by `ResultSetMetaData.getColumnLabel` (verbatim case). Duplicate column labels throw `DuplicateColumnLabelException` before row mapping on all query paths.
- **LOB and Array detachment (#87)**: `Blob`, `Clob`/`NClob`, `SQLXML`, and `Array` values are materialized and their locators freed before closing the `ResultSet`.
- **`autoCommit=false` rejection (#88)**: `JdbcProtocol` and `JDBCClient` reject `HikariConfig` with `isAutoCommit == false` at initialization.
- **Batch primary failure preservation (#84)**: Rollback/cleanup exceptions are attached via `Throwable.addSuppressed` onto the primary failure; a connection whose rollback fails is evicted via `pool.evictConnection` instead of restoring `autoCommit = true`.
- **SQL identifier validation (#124)**: `DBInsertAction` and `DBBatchAction` validate table and static column names via `SqlIdentifier.validate`.

### Since 1.3.0

- **Immutable Java `QueryActionBuilder.check(...)` (#80)**: `check(...)` returns a new `QueryActionBuilder` instance without mutating the receiver.
- **Chained Scala `.check(...)` appends (#79)**: Repeated `.check(...)` calls append checks in declaration order instead of replacing prior checks.
- **Batch execution order (#82)**: Operations execute in declared order; only adjacent statements with identical SQL text share a prepared statement batch.
- **VU continuation guarantees (#77, #78)**: Unresolved `requestName` EL and exceptions thrown inside checks report `KO` and invoke `next` exactly once.
