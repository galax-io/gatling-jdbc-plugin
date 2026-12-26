# Java and Kotlin API Reference

Reference for `org.galaxio.gatling.javaapi.JdbcDsl`, `org.galaxio.gatling.javaapi.actions`, and `org.galaxio.gatling.javaapi.check`.

For protocol configuration, see [Protocol and Pool Configuration Reference](protocol.md). For checks and diagnostics, see [Checks, Results, and Diagnostics](checks-and-results.md).

> The next release (1.9.0, not released yet) marks the whole `org.galaxio.gatling.javaapi` facade deprecated, for removal. See [behavior changes](compatibility-and-versions.md#next-release-after-180).

## Imports

**Java:**

```java
import static io.gatling.javaapi.core.CoreDsl.*;
import static org.galaxio.gatling.javaapi.JdbcDsl.*;
import org.galaxio.gatling.javaapi.check.simpleCheckType;
```

**Kotlin:**

```kotlin
import io.gatling.javaapi.core.CoreDsl.*
import org.galaxio.gatling.javaapi.JdbcDsl.*
import org.galaxio.gatling.javaapi.check.simpleCheckType
```

## `JdbcDsl` static entry points

| Method | Signature | Returns | Notes |
|---|---|---|---|
| `DB` | `public static JdbcProtocolBuilderBase DB()` | `JdbcProtocolBuilderBase` | Entry point for protocol builder. |
| `jdbc` | `public static DBBaseAction jdbc(@Nonnull String name)` | `DBBaseAction` | Supports Gatling EL in `name`. |
| `insertInto` | `public static BatchInsertBaseAction insertInto(@Nonnull String tableName, String... columns)` | `BatchInsertBaseAction` | Batch insert helper. |
| `insetInto` | `@Deprecated public static BatchInsertBaseAction insetInto(@Nonnull String tableName, String... columns)` | `BatchInsertBaseAction` | Deprecated typo alias for `insertInto`. |
| `update` | `public static BatchUpdateBaseAction update(@Nonnull String tableName)` | `BatchUpdateBaseAction` | Batch update helper. |
| `simpleCheck` | `public static Check.Simple<...> simpleCheck(simpleCheckType checkType)` | Gatling check | Built-in `NonEmpty` or `Empty` predicate. |
| `allResults` | `public static CheckBuilder.Final<...> allResults()` | `CheckBuilder.Final` | Captures full result list; supports `.saveAs(String)`. |

## `DBBaseAction` (`jdbc(name)`)

| Method | Signature | Returns |
|---|---|---|
| `query` | `public QueryActionBuilder query(String sql)` | `QueryActionBuilder` |
| `queryP` | `public QueryActionParamsStep queryP(String sql)` | `QueryActionParamsStep` |
| `insertInto` | `public DBInsertActionValuesStep insertInto(String tableName, String... columns)` | `DBInsertActionValuesStep` |
| `rawSql` | `public RawSqlActionBuilder rawSql(String queryString)` | `RawSqlActionBuilder` |
| `call` | `public DBCallActionParamStep call(String procedureName)` | `DBCallActionParamStep` |
| `rawCall` | `public RawCallActionBuilder rawCall(String text)` | `RawCallActionBuilder` |
| `batch` | `public BatchActionBuilder batch(BatchAction... actions)` | `BatchActionBuilder` |

## Query actions (`QueryActionParamsStep`, `QueryActionBuilder`)

### `QueryActionParamsStep`

- **Signature**: `public QueryActionBuilder params(Map<String, Object> values)`
- **Parameters**: `values` — map of placeholder name to parameter value or Gatling EL string.

### `QueryActionBuilder`

Implements `io.gatling.javaapi.core.ActionBuilder`.

| Method | Signature | Behavior |
|---|---|---|
| `check` | `public QueryActionBuilder check(Object... checks)` | Delegates to `check(Arrays.asList(checks))`. |
| `check` | `public QueryActionBuilder check(List<Object> checks)` | Returns a **new** `QueryActionBuilder` with `checks` appended. The receiver is unmodified. Throws `IllegalArgumentException` if an element is not a supported check object (`Check.Simple` or `CheckBuilder.Final.Default`). |
| `maxRows` | `public QueryActionBuilder maxRows(int n)` | Returns a **new** `QueryActionBuilder` with row cap `n` (`n > 0`). |

> **Upgrading from before 1.3.0:** `QueryActionBuilder.check(...)` no longer mutates the builder in place. Always assign or chain the returned `QueryActionBuilder`; ignoring the return value registers no checks. Reusing a shared base builder across branches leaves the original unchanged.

```java
QueryActionBuilder base = jdbc("select users").query("SELECT * FROM users");

// Ignored return value — registers NO checks:
base.check(simpleCheck(simpleCheckType.NonEmpty));

// Assign or chain to register checks:
QueryActionBuilder checked = base.check(simpleCheck(simpleCheckType.NonEmpty));
```

## Insert actions (`DBInsertActionValuesStep`, `DBInsertActionBuilder`)

- `DBInsertActionValuesStep.values(Map<String, Object> vals): DBInsertActionBuilder`

## Raw SQL actions (`RawSqlActionBuilder`)

- `DBBaseAction.rawSql(String queryString): RawSqlActionBuilder` — implements `ActionBuilder`.

## Stored procedure actions (`DBCallActionParamStep`, `DBCallActionBuilder`)

Both `DBCallActionParamStep` and `DBCallActionBuilder` have:

- `param(String name, Object value): DBCallActionBuilder` — adds an IN parameter after the ones already declared. A `String` value may hold Gatling EL; any other value is bound as it is, and `null` binds SQL `NULL`.
- `outParam(String name, int type): DBCallActionBuilder` — adds an OUT parameter, typed by a `java.sql.Types` constant, after the ones already declared. After the call its value is stored in the Gatling session under `name`.

The order of the calls is the order of the arguments, inside the IN parameters and inside the OUT ones; in the generated `CALL` text the IN parameters always come before the OUT ones. Each call returns a new builder.

Deprecated, behavior unchanged:

- `DBCallActionParamStep.params(Map<String, Object> values): DBCallActionBuilder`
- `DBCallActionBuilder.outParams(Map<String, Integer> params): DBCallActionBuilder` — replaces the OUT parameters declared so far.

Both take the order of the map, and `Map.of` keeps no order; use `param` and `outParam`, or `rawCall`, where the text sets the positions.

## Call actions with your own text (`RawCallActionBuilder`)

- `DBBaseAction.rawCall(String text): RawCallActionBuilder` — implements `ActionBuilder`. `text` is the whole text of the call with `{name}` placeholders: `{call f({a}, {o})}`, `{ {r} = call f({a}) }` or a plain `CALL p({a})`. Gatling EL in `text` becomes part of the SQL.
- `RawCallActionBuilder.params(Map<String, Object> values): RawCallActionBuilder` — IN values bound by placeholder name; replaces earlier values.
- `RawCallActionBuilder.outParams(Map<String, Integer> params): RawCallActionBuilder` — OUT parameters bound by placeholder name, each typed by a `java.sql.Types` constant; replaces earlier ones. Values are stored in the Gatling session under their names.

Both are optional, and the order of the maps does not matter. The request fails before a connection is taken when the text starts with `{? = call`, when a placeholder is unbound or left open, when an IN or OUT name is not in the text, or when a name is both IN and OUT. See [How to execute stored procedures and functions](../how-to/call-stored-procedures.md).

## Batch actions (`BatchAction` implementations)

`BatchAction` is implemented by `BatchInsertBaseAction`, `BatchInsertAction`, `BatchUpdateBaseAction`, `BatchUpdateAction`, and `BatchParameterizedUpdateAction` (only `BatchInsertAction`, `BatchUpdateAction`, and `BatchParameterizedUpdateAction` are accepted by `batch(...)`).

### `BatchInsertBaseAction`

- `public BatchInsertAction values(Map<String, Object> ps)`

### `BatchUpdateBaseAction`

- `public BatchUpdateValuesStepAction set(Map<String, Object> values)`

### `BatchUpdateValuesStepAction`

| Method | Signature | Behavior / validation |
|---|---|---|
| `where` | `public BatchUpdateAction where(String whereExpression)` | Static `WHERE` clause. Rejects `#{` at construction time (`IllegalArgumentException`). |
| `where` | `public BatchParameterizedUpdateAction where(String whereClause, Map<String, Object> params)` | Parameterized `WHERE` clause (`{name}` placeholders bound via `params` or `set` values). Rejects `#{`, duplicate param names, `SET` collisions, and unbound/unresolved placeholders at construction time. |
| `all` | `public BatchUpdateAction all()` | Updates all rows (no `WHERE` clause). |

> **Note:** `BatchUpdateValuesStepAction` in the Java facade exposes only the safe `where(String)` and `where(String, Map<String, Object>)` overloads and `all()`; it has no `Expression<String>` overload.

## Parameter type preservation

When converting `Map<String, Object>` arguments (`params`, `values`, `set`, `where`) for JDBC binding:

- `String` values are evaluated for Gatling EL (`#{...}`) against the session while plain strings remain `String`.
- `Integer` (`Int`), `Long`, `Double`, `Boolean`, `BigDecimal`, `UUID`, `LocalDateTime`, `java.sql.Timestamp`, `java.sql.Date`, `java.sql.Time`, and `null` have dedicated JDBC parameter bindings, the same on prepared and callable statements: `null` binds SQL `NULL` via `setObject(..., null)`, `UUID` binds via `setObject`, and `LocalDateTime` binds via `setTimestamp`.
- Any other non-`String` type (such as `Float`, `Short`, `LocalDate`, or `Instant`) is converted to a string via `.toString()` and bound via `setString`.

## `simpleCheckType` enum (`org.galaxio.gatling.javaapi.check.simpleCheckType`)

| Value | Condition on `List<Map<String, Object>>` result |
|---|---|
| `NonEmpty` | `result.nonEmpty` |
| `Empty` | `result.isEmpty` |
