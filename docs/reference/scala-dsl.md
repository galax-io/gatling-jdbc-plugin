# Scala DSL Reference

Reference for `org.galaxio.gatling.jdbc.Predef`, `org.galaxio.gatling.jdbc.JdbcDsl`, `org.galaxio.gatling.jdbc.actions.actions`, and `org.galaxio.gatling.jdbc.db`.

For protocol configuration, see [Protocol and Pool Configuration Reference](protocol.md). For checks, see [Checks, Results, and Diagnostics](checks-and-results.md).

> The next release (1.9.0, not released yet) marks `Predef` / `JdbcDsl`, `allResults`, `allRecordsCheck` and the single-pool connection builder deprecated. See [behavior changes](compatibility-and-versions.md#next-release-after-180).

## Imports

```scala
import io.gatling.core.Predef._
import org.galaxio.gatling.jdbc.Predef._
```

`org.galaxio.gatling.jdbc.Predef` extends `JdbcDsl`, which mixes in `JdbcCheckSupport`.

## Top-level DSL entry points (`JdbcDsl`)

| Method | Signature | Returns |
|---|---|---|
| `DB` | `def DB: JdbcProtocolBuilderBase.type` | `JdbcProtocolBuilderBase` |
| `jdbc` | `def jdbc(name: Expression[String]): DBBaseAction` | `DBBaseAction` |
| `insertInto` | `def insertInto(tableName: Expression[String], columns: Columns): BatchInsertBaseAction` | `BatchInsertBaseAction` (for `batch`) |
| `update` | `def update(tableName: Expression[String]): BatchUpdateBaseAction` | `BatchUpdateBaseAction` (for `batch`) |

## `DBBaseAction` (`jdbc(requestName)`)

Created by `jdbc(name: Expression[String])`.

| Method | Signature | Returns | Notes |
|---|---|---|---|
| `query` | `def query(sql: Expression[String]): QueryActionBuilder` | `QueryActionBuilder` | Executes SQL via `PreparedStatement` with no bound parameters. |
| `queryP` | `def queryP(sql: Expression[String]): QueryActionParamsStep` | `QueryActionParamsStep` | Prepared statement with `{name}` placeholders. |
| `insertInto` | `def insertInto(tableName: Expression[String], columns: Columns): DBInsertActionValuesStep` | `DBInsertActionValuesStep` | Standalone insert action. |
| `rawSql` | `def rawSql(queryString: Expression[String]): RawSqlActionBuilder` | `RawSqlActionBuilder` | Executes free-form SQL via `Statement.execute`. |
| `call` | `def call(procedureName: Expression[String]): DBCallActionParamsStep` | `DBCallActionParamsStep` | Stored procedure call (`CallableStatement`). |
| `rawCall` | `def rawCall(text: Expression[String]): RawCallActionBuilder` | `RawCallActionBuilder` | Call with your own text, JDBC escape forms included (`CallableStatement`). |
| `batch` | `def batch(actions: BatchAction*): BatchActionBuilder` | `BatchActionBuilder` | Executes `BatchAction` items in one transaction. |

## Query actions (`QueryActionParamsStep`, `QueryActionBuilder`)

### `QueryActionParamsStep`

- **Signature**: `def params(ps: (String, Expression[Any])*): QueryActionBuilder`
- **Parameters**: `ps` — key-value pairs mapping `{name}` placeholder names in `sql` to Gatling `Expression[Any]` values.
- **Returns**: `QueryActionBuilder`

### `QueryActionBuilder`

Extends `io.gatling.core.action.builder.ActionBuilder`.

| Method | Signature | Parameters | Returns | Behavior / constraints |
|---|---|---|---|---|
| `check` | `def check(newChecks: JdbcCheck*): QueryActionBuilder` | `newChecks: JdbcCheck*` | New `QueryActionBuilder` | Appends `newChecks` to existing `checks` in declaration order. |
| `maxRows` | `def maxRows(n: Int): QueryActionBuilder` | `n: Int` | New `QueryActionBuilder` | Requires `n > 0` (`IllegalArgumentException` otherwise). Enforced on both check and discard paths; exceeding `n` fails the request (`MaxRowsExceededException`). |

**Example:**

```scala
jdbc("find active user")
  .queryP("SELECT id, name FROM users WHERE id = {id} AND status = {status}")
  .params("id" -> "#{userId}", "status" -> "active")
  .maxRows(10)
  .check(
    simpleCheck(_.nonEmpty),
    allResults.saveAs("users"),
  )
```

## Insert actions (`Columns`, `DBInsertActionValuesStep`, `DBInsertActionBuilder`)

### `Columns`

- **Signature**: `case class Columns(names: String*)`
- **Import**: `org.galaxio.gatling.jdbc.actions.actions.Columns` (`Predef` does not export it)
- **Parameters**: Column names validated against `SqlIdentifier.validate` at execution time.

### `DBInsertActionValuesStep`

- **Signature**: `def values(values: (String, Expression[Any])*): DBInsertActionBuilder`
- **Parameters**: Column-name to `Expression[Any]` pairs matching `Columns`.
- **Generated SQL**: `INSERT INTO <tableName> (<col1>,<col2>,...) VALUES({col1},{col2},...)`
- **Errors**: Invalid `tableName` or column name fails validation with `InvalidSqlIdentifierException` (`safeMessage` on KO path). Missing column value fails parameter binding.

**Example:**

```scala
jdbc("insert user")
  .insertInto("users", Columns("id", "name", "email"))
  .values("id" -> 1, "name" -> "#{userName}", "email" -> "#{email}")
```

## Raw SQL actions (`RawSqlActionBuilder`)

- **Signature**: `case class RawSqlActionBuilder(requestName: Expression[String], query: Expression[String]) extends ActionBuilder`
- **Execution**: Resolves `query` against the session and calls `Statement.execute(sql)`. Returns no result rows and accepts no checks.

**Example:**

```scala
jdbc("create table")
  .rawSql("CREATE TABLE IF NOT EXISTS users (id INT PRIMARY KEY, name VARCHAR(100))")
```

## Stored procedure calls (`DBCallActionParamsStep`, `DBCallActionBuilder`)

### `DBCallActionParamsStep`

- **Signature**: `def params(ps: (String, Expression[Any])*): DBCallActionBuilder`
- **Parameters**: `ps` — IN parameter name-value pairs in declaration order.

### `DBCallActionBuilder`

- **Signature**: `def outParams(ps: (String, Int)*): DBCallActionBuilder`
- **Parameters**: `ps` — OUT parameter name to `java.sql.Types` SQL type code pairs.
- **Generated SQL**:
  - Without `outParams`: `CALL <procedureName> ({in1},{in2},...)`
  - With `outParams`: `CALL <procedureName> ({in1},{in2}, out1 =>{out1},out2 =>{out2})`
  - With `outParams` and no IN parameters: `CALL <procedureName> (out1 =>{out1},out2 =>{out2})`
  - On PostgreSQL, list `outParams` in the order the procedure declares them: the driver hands the values out by position.
- **Session output**: Each OUT parameter value returned by `CallableStatement.getObject` is stored in the Gatling `Session` under its parameter name (accessible via `#{outParamName}`).
- **Errors**:
  - `procedureName` failing `SqlIdentifier.validate` triggers KO before SQL assembly.
  - Any `outParams` name missing from SQL placeholders throws `IllegalArgumentException`.

**Example:**

```scala
jdbc("call procedure")
  .call("my_procedure")
  .params("inParam" -> "#{value}")
  .outParams("outResult" -> java.sql.Types.INTEGER)
```

## Call actions with your own text (`RawCallActionBuilder`)

`jdbc(name).rawCall(text)` sends the whole text of the call you write, the way `rawSql` sends a statement.

- **Forms**: `{call f({a}, {o})}` and `{ {r} = call f({a}) }` keep their outer braces (the JDBC escape forms; `r` names the return value); a plain `CALL p({a}, {b})` is read as written. Each `{name}` becomes `?`.
- **`params`**: `def params(ps: (String, Expression[Any])*): RawCallActionBuilder` — IN values bound by placeholder name; replaces earlier values.
- **`outParams`**: `def outParams(ps: (String, Int)*): RawCallActionBuilder` — OUT parameters bound by placeholder name, typed by `java.sql.Types` constants; replaces earlier ones. Each value is stored in the Gatling `Session` under its name.
- Both are optional; the text sets the positions, so the order of the pairs does not matter.
- **Errors** (KO before a connection is taken):
  - the text starts with `{? = call` (`UnnamedReturnValueException`, the message is in the report);
  - a placeholder is bound by neither `params` nor `outParams`, or has no closing `}`;
  - an IN or OUT name is not in the text;
  - a name is both IN and OUT (INOUT is not supported).
- **Gatling EL** in `text` becomes part of the SQL, as in `rawSql`; pass data through `{name}` and `params`.

**Example:**

```scala
jdbc("function with OUT parameters")
  .rawCall("{call compute_totals({customerId}, {total}, {currency})}")
  .params("customerId" -> "#{customerId}")
  .outParams("total" -> java.sql.Types.NUMERIC, "currency" -> java.sql.Types.VARCHAR)
```

## Batch actions (`BatchAction`, `BatchActionBuilder`)

`jdbc(name).batch(actions: BatchAction*)` executes `BatchInsertAction`, `BatchUpdateAction`, and `BatchParameterizedUpdateAction` inside a single plugin-managed transaction.

### Batch insert (`BatchInsertBaseAction`)

- **Signature**: `insertInto(tableName: Expression[String], columns: Columns).values(values: (String, Expression[Any])*): BatchInsertAction`

### Batch update (`BatchUpdateBaseAction`, `BatchUpdateValuesStepAction`)

`update(tableName: Expression[String]).set(updateValues: (String, Expression[Any])*)` returns `BatchUpdateValuesStepAction` with four terminal operations:

| Member | Signature | Parameters / validation | Returns |
|---|---|---|---|
| `where` (static) | `def where(whereClause: String): BatchUpdateAction` | Throws `IllegalArgumentException` at build time if `whereClause` contains `#{`. `{name}` placeholders referencing `SET` names retain binding. | `BatchUpdateAction` |
| `where` (parameterized) | `def where(whereClause: String, params: (String, Expression[Any])*): BatchParameterizedUpdateAction` | Throws `IllegalArgumentException` at build time if: `whereClause` contains `#{`; `params` has duplicate names; any param name collides with a `SET` column name; any param has no matching `{placeholder}`; or any `{placeholder}` resolves to neither `params` nor `SET` names. | `BatchParameterizedUpdateAction` |
| `where` (deprecated) | `@deprecated(..., "1.5.0") def where(whereExpression: Expression[String]): BatchUpdateAction` | Escape hatch; interpolates resolved expression directly into SQL `WHERE`. | `BatchUpdateAction` |
| `all` | `val all: BatchUpdateAction` | Generates `UPDATE <table> SET ...` with no `WHERE` clause. | `BatchUpdateAction` |

**Example:**

```scala
jdbc("batch users").batch(
  insertInto("users", Columns("id", "name")).values("id" -> 1, "name" -> "Alice"),
  update("users").set("status" -> "BLOCKED").where("email = {email}", "email" -> "#{userEmail}"),
  update("users").set("active" -> true).all,
)
```

## `SQL`, `SqlWithParam`, and `ParamVal` (`org.galaxio.gatling.jdbc.db`)

### `ParamVal` ADT

| Case | Field | JDBC binding (`PreparedStatementOps` / `CallableStatementOps`) |
|---|---|---|
| `IntParam` | `v: Int` | `setInt(index, v)` |
| `LongParam` | `v: Long` | `setLong(index, v)` |
| `DoubleParam` | `v: Double` | `setDouble(index, v)` |
| `StrParam` | `v: String` | `setString(index, v)` |
| `BooleanParam` | `v: Boolean` | `setBoolean(index, v)` |
| `DateParam` | `v: java.time.LocalDateTime` | `setTimestamp(index, Timestamp.valueOf(v))` |
| `UUIDParam` | `v: java.util.UUID` | `setObject(index, v)` |
| `BigDecimalParam` | `v: java.math.BigDecimal` | `setBigDecimal(index, v)` |
| `TimestampParam` | `v: java.sql.Timestamp` | `setTimestamp(index, v)` |
| `SqlDateParam` | `v: java.sql.Date` | `setDate(index, v)` |
| `SqlTimeParam` | `v: java.sql.Time` | `setTime(index, v)` |
| `NullParam` | — | `setObject(index, null)` |

### `SQL.withParamsMap` type mapping

| Scala / JVM runtime value | Mapped `ParamVal` |
|---|---|
| `Int` | `IntParam` |
| `Long` | `LongParam` |
| `Double` | `DoubleParam` |
| `String` (including `"NULL"`) | `StrParam` |
| `java.time.LocalDateTime` | `DateParam` |
| `Boolean` | `BooleanParam` |
| `java.util.UUID` | `UUIDParam` |
| `BigDecimal` (Scala), `java.math.BigDecimal` | `BigDecimalParam` |
| `java.sql.Timestamp` | `TimestampParam` |
| `java.sql.Date` | `SqlDateParam` |
| `java.sql.Time` | `SqlTimeParam` |
| `ParamVal` | Passed through unchanged |
| `null` | `NullParam` |
| Any other non-null value | `StrParam(v.toString)` |

### Placeholder interpolation

- Named placeholders `{name}` outside single-quoted string literals `'...'`, double-quoted identifiers `"..."`, line comments `-- ...`, and block comments `/* ... */` are replaced with ` ?` and indexed left-to-right (1-based).
- Repeated `{name}` placeholders bind all occurrences to the same parameter value.
- An unbound `{name}` placeholder throws `IllegalArgumentException` at execution time before the SQL statement runs when at least one parameter is provided.
