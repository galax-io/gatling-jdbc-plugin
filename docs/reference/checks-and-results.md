# Checks, Results, and Diagnostics Reference

Reference for query checks, JDBC result-set materialization, SQL identifier validation, and KO error reporting.

## Checks (`JdbcCheckSupport`, `JdbcDsl`)

`JdbcCheck` is `io.gatling.core.check.Check[List[Map[String, Any]]]` (`AllRecordResult = List[Map[String, Any]]`). Only `QueryActionBuilder` (`query` and `queryP`) supports checks.

### Scala checks (`org.galaxio.gatling.jdbc.check.JdbcCheckSupport`)

| Member | Signature / type | Behavior |
|---|---|---|
| `simpleCheck` | `def simpleCheck(f: AllRecordResult => Boolean): JdbcCheck` | Returns `CheckResult.NoopCheckResultSuccess` when `f(response)` is `true`, or `"Jdbc check failed".failure` when `false`. |
| `allResults` | `val allResults: CheckBuilder.Find.Default[JdbcAllRecordCheckType, AllRecordResult, AllRecordResult]` | Extracts the full `List[Map[String, Any]]`; supports Gatling check combinators (`.saveAs("key")`, `.is(...)`, `.exists`, etc.). |
| `allRecordsCheck` | `val allRecordsCheck: JdbcAllRecordsCheck.type` | Wraps a `JdbcCheck` to attach conditional `.checkIf(condition)` guards. |

### Java / Kotlin checks (`org.galaxio.gatling.javaapi.JdbcDsl`)

| Member | Signature | Behavior |
|---|---|---|
| `simpleCheck` | `simpleCheck(simpleCheckType checkType)` | Supports `simpleCheckType.NonEmpty` and `simpleCheckType.Empty`. |
| `allResults()` | `allResults()` | Returns `CheckBuilder.Final[...]` for `.saveAs("key")` and Gatling assertions. |

### Check execution and failure semantics

- **No checks configured**: `DBQueryAction` calls `JDBCClient.executeSelectDiscard` — drains the `ResultSet` with `TYPE_FORWARD_ONLY`, `CONCUR_READ_ONLY`, and `fetchSize = 1000` inside a read transaction without retaining rows in memory.
- **Checks configured**: `DBQueryAction` calls `JDBCClient.executeSelect` — materializes rows into `List[Map[String, Any]]`, then evaluates `checks` in declaration order.
- **Check failure or thrown exception**: Any returned `Failure` or `NonFatal` exception thrown inside a check predicate is caught and reported as `KO` with response code `Some("Check ERROR")` and the error message. The original session is marked failed when a check throws; the post-check session is marked failed when a check evaluates to failure.

## Result-set mapping and limits (`org.galaxio.gatling.jdbc.db`)

### Column labels

- Row map keys are read from `ResultSetMetaData.getColumnLabel(i)` (respecting `AS` aliases, verbatim case), not `getColumnName`.
- **Duplicate labels**: `validatedResultLabels` checks column labels before reading the first row on **both** materialized and discard paths. Any duplicate label throws `DuplicateColumnLabelException` naming the duplicated labels (`KO`).

### `maxRows` cap (`QueryActionBuilder.maxRows(n)`)

- **Constraint**: `n > 0` (`IllegalArgumentException` at build time if `n <= 0`).
- **Runtime behavior**: Enforced on both `executeSelect` and `executeSelectDiscard`. When `n < Int.MaxValue`, sets driver hint `stmt.setMaxRows(n + 1)` (does not call `setLargeMaxRows`). If the query returns more than `n` rows, throws `MaxRowsExceededException` (`IllegalStateException` with `SafeDiagnosticMessage`) without mapping or detaching the overflow row.

### LOB and Array detachment (`db.detach`)

Before closing the `ResultSet`, `db.record` copies driver-managed locators into JVM values and frees the locator:

| JDBC locator type | Detached JVM value | Limit / cleanup |
|---|---|---|
| `java.sql.Blob` | `Array[Byte]` | Length must fit `Int.MaxValue` (`IllegalStateException` otherwise); `blob.free()` called in `finally`. |
| `java.sql.Clob` (including `NClob`) | `String` (`""` when length is `0`) | Length must fit `Int.MaxValue`; `clob.free()` called in `finally`. |
| `java.sql.SQLXML` | `String` (`xml.getString`) | `xml.free()` called in `finally`. |
| `java.sql.Array` | `Vector[Any]` (each element recursively detached) | `array.free()` called in `finally`. |
| `null` / other objects | Unchanged | — |

## SQL identifier grammar (`SqlIdentifier`)

Applied to table names (`insertInto`, `update`), static column names (`Columns`, `set` keys), and procedure names (`call`).

- **Segments**: At most `3` dot-separated segments (e.g., `catalog.schema.table`). Empty segments (leading `.`, trailing `.`, `..`) are rejected.
- **Unquoted segment**: Matches `[A-Za-z_][A-Za-z0-9_$]{0,127}`.
- **Quoted segment**: ANSI `"..."` (escape `"` by doubling `""`) or backtick `` `...` `` (escape `` ` `` by doubling `` `` ``), minimum length 3 (non-empty body).
- **Forbidden characters anywhere**: `{`, `}`, and NUL (`\u0000`).
- **Errors**: Fails with `InvalidSqlIdentifierException`. Its `safeMessage` (without the rejected value) is reported to the KO/crash path; the full message is logged at `DEBUG` on `org.galaxio.gatling.jdbc.actions.ActionBase`.

## Error reporting and KO format (`ActionBase`, `Redaction`)

All five action types (`DBQueryAction`, `DBInsertAction`, `DBBatchAction`, `DBCallAction`, `DBRawQueryAction`) route failures through `ActionBase`:

- **Session resolution failure** (e.g., unresolved Gatling EL in `requestName`, `sql`, `params`, or invalid `SqlIdentifier`): Calls `statsEngine.logRequestCrash` and emits a `KO` response with response code `"ERROR"`, using the action's fallback `name` if `requestName` itself failed to resolve.
- **Database / execution failure** (`reportError`): Emits `KO` with response code `"ERROR"` and a value-free message from `Redaction.koMessage` (maximum `512` characters; truncated messages end with `…`):

| Exception type | Message recorded in Gatling stats/reports |
|---|---|
| `SafeDiagnosticMessage` (e.g. `MaxRowsExceededException`) | `<ClassName>: <message>` |
| `java.sql.SQLException` | `<ClassName> [SQLState=<state>, code=<vendorCode>]` |
| Wrapper exception with cause | `<OuterClassName> caused by <describedCause>` |
| Other `Throwable` | `<ClassName>` |
| Suppressed cleanup failures | ` [cleanup also failed: <up to 3 entries> (+N more)]` |

Raw throwables (including full driver error text, suppressed exceptions, and stack traces) are written only to the `org.galaxio.gatling.jdbc.actions.ActionBase` SLF4J logger when `DEBUG` is enabled.
