# Java and Kotlin API Reference

Reference for `org.galaxio.gatling.javaapi.JdbcDsl`, `org.galaxio.gatling.javaapi.actions`, `org.galaxio.gatling.javaapi.check`, and `org.galaxio.gatling.javaapi.internal.Utils`.

For protocol configuration, see [Protocol and Pool Configuration Reference](protocol.md). For checks and diagnostics, see [Checks, Results, and Diagnostics](checks-and-results.md).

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

- `DBCallActionParamStep.params(Map<String, Object> values): DBCallActionBuilder`
- `DBCallActionBuilder.outParams(Map<String, Integer> params): DBCallActionBuilder` — maps parameter name to `java.sql.Types` constant; stores returned OUT values in the Gatling session under the parameter name.

## Batch actions (`BatchAction` implementations)

`BatchAction` is implemented by `BatchInsertBaseAction`, `BatchInsertAction`, `BatchUpdateBaseAction`, `BatchUpdateAction`, and `BatchParameterizedUpdateAction`.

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

## Parameter type preservation (`Utils.getSeq`)

When converting `Map<String, Object>` arguments (`params`, `values`, `set`, `where`) for the Scala layer:

- `String` values are passed to `Expressions.toExpression((String) value, Object.class)` so Gatling EL (`#{...}`) resolves from the session while plain strings remain `String`.
- Non-`String` values (`Integer`, `Long`, `Double`, `Boolean`, `UUID`, `LocalDateTime`, `null`, etc.) are wrapped with `Expressions.toStaticValueExpression(value)` so their runtime JVM type is preserved for JDBC binding (`SQL.withParamsMap`) instead of calling `.toString()`.

## `simpleCheckType` enum (`org.galaxio.gatling.javaapi.check.simpleCheckType`)

| Value | Condition on `List<Map<String, Object>>` result |
|---|---|
| `NonEmpty` | `result.nonEmpty` |
| `Empty` | `result.isEmpty` |
