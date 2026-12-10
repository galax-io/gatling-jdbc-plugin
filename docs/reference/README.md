# Reference

Technical reference for `galax-io/gatling-jdbc-plugin`, organized by public API surface and runtime contract.

## Reference pages

- [Protocol and Pool Configuration](protocol.md) — `DB` / `DB()` entry points, builder steps, `HikariConfig` integration, pool defaults, timeout rounding, and startup validation.
- [Scala DSL](scala-dsl.md) — `org.galaxio.gatling.jdbc` entry points, action builders, batch operations, `Columns`, `SQL`, and `ParamVal` types.
- [Java and Kotlin API](java-kotlin-api.md) — `org.galaxio.gatling.javaapi` facade classes, method signatures, parameter type preservation, and `simpleCheckType`.
- [Checks, Results, and Diagnostics](checks-and-results.md) — Query check builders, row mapping, LOB detachment, `maxRows`, identifier grammar, and KO error formatting.
- [Compatibility, Dependencies, and Behavior Changes](compatibility-and-versions.md) — Build/runtime toolchain versions and documented behavior changes across 1.3.0, 1.4.0, and 1.5.0.

## Package map

| Package | Role | Source location |
|---|---|---|
| `org.galaxio.gatling.jdbc` | Scala `Predef`, `JdbcDsl`, and `JdbcCheck` type alias | `src/main/scala/org/galaxio/gatling/jdbc/` |
| `org.galaxio.gatling.jdbc.protocol` | Protocol builder, HikariCP wiring, thread pool, credential redaction | `src/main/scala/org/galaxio/gatling/jdbc/protocol/` |
| `org.galaxio.gatling.jdbc.actions` | Action builders and Gatling `ChainableAction` implementations | `src/main/scala/org/galaxio/gatling/jdbc/actions/` |
| `org.galaxio.gatling.jdbc.check` | `JdbcCheckSupport` and `JdbcAllRecordsCheck` | `src/main/scala/org/galaxio/gatling/jdbc/check/` |
| `org.galaxio.gatling.jdbc.db` | `JDBCClient`, `SQL`, `ParamVal`, `SqlIdentifier`, `ResultSet` mapping, exceptions | `src/main/scala/org/galaxio/gatling/jdbc/db/` |
| `org.galaxio.gatling.javaapi` | Java and Kotlin DSL facade (`JdbcDsl`, `protocol`, `actions`, `check`) | `src/main/java/org/galaxio/gatling/javaapi/` |
