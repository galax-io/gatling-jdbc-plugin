# gatling-jdbc-plugin — Agent Guide

JDBC plugin for Gatling: query, insert, batch, raw SQL and stored-procedure load testing. A published library, `org.galaxio:gatling-jdbc-plugin_2.13`: its public Scala and Java APIs are compatibility-sensitive.

## Role

Principal Engineer: Scala, Java and Kotlin, Gatling plugin design, JDBC and connection pooling, load testing. The principles of this repository are in `.specify/memory/constitution.md`.

## Stack

Scala 2.13.18 on sbt 2.0.12, Java 17+ (CI: Temurin 17), Gatling 3.13.5 (`Provided`). HikariCP; a Java API facade (`javaapi`) usable from Kotlin; ScalaTest, H2 and PostgreSQL via Testcontainers, scoverage, MiMa.

## Commands

```bash
# hooks         scripts/install-hooks.sh once per clone (brew install lefthook sbt ktlint shfmt); the hook runs lefthook.yml, CI checks the same
# install       sbt update Test/compile scalafmtCheckAll scalafmtSbtCheck mimaReportBinaryIssues coverage update coverageOff
# test          sbt test
# release-check sbt clean compile test
# release-check sbt mimaReportBinaryIssues
# release-check sbt doc
# release-check sbt coverage "Gatling / testOnly org.galaxio.performance.jdbc.test.DebugTest" test coverageReport coverageOff
```

A change is done when the tests above pass and the jobs of `lefthook.yml`, the formatters and linters, find nothing; run them by hand where the hook does not run. The `# release-check` lines are what the release checks besides: run one when the change touches what it checks.

## Structure

`src/main/scala/org/galaxio/gatling/jdbc/` -> the Scala DSL and runtime: `protocol/` protocol model, builders, Gatling wiring and connection settings, `actions/` query, insert, batch, raw SQL and stored-procedure actions and builders, `db/` JDBC client, blocking execution, statements, resource handling and SQL helpers, `check/` and `internal/` check materialization, result extraction and DSL helpers; `src/main/java/org/galaxio/gatling/javaapi/` -> the Java/Kotlin facade; `src/test/{scala,java,kotlin}/` -> regression, integration and usage coverage.

## Architecture

Protocol config builds shared JDBC components, actions call the DB layer, checks map database results back into Gatling sessions. Treat the Scala DSL, Java builders, defaults and plugin semantics as compatibility-sensitive.

JDBC interactions are blocking and driver-dependent: review pool sizing, resource cleanup, transaction boundaries, timeout handling, error propagation and thread behaviour carefully. Changes in `db/`, resource lifecycle, protocol wiring or action execution can affect both correctness and observability under load. Apply SOLID when it improves clarity and testability; prefer KISS and DRY, but avoid premature abstraction in public APIs.

## Test Model

The test strategy is the constitution's Principle II; this is how each layer runs.

| Layer | What it covers | Run |
|---|---|---|
| unit and H2 | specs under `src/test/scala/org/galaxio/gatling/jdbc/`, the database paths against in-memory H2 | `sbt test` |
| PostgreSQL | real PostgreSQL through Testcontainers (`PostgreSQLIntegrationSpec`); needs Docker | `sbt test` |
| Gatling example | `DebugTest`, the whole DSL in a simulation on H2 | `sbt "Gatling / testOnly org.galaxio.performance.jdbc.test.DebugTest"` |
| coverage | floors of 80 percent statement and 82 percent branch in `build.sbt` | `sbt coverage "Gatling / testOnly org.galaxio.performance.jdbc.test.DebugTest" test coverageReport coverageOff` |
| binary compatibility | MiMa against `mimaPreviousArtifacts` in `build.sbt` | `sbt mimaReportBinaryIssues` |
| shell | hermetic bash suites of the scripts and git hooks | `bash <suite>` for each `scripts/*_test.sh` and `.githooks/*_test.sh` |

On sbt 2 `sbt test` is incremental (`testQuick`): it runs what its cache does not already hold as passed, so a success can mean that no test ran. CI restores no sbt task cache.

## Boundaries

**Always:** preserve backward compat for published public APIs and any downstream consumers. `build.sbt` + `project/` = dependency truth, `.github/workflows/` = CI/release truth. Prefer small, clear, backward-compatible changes unless the task requires otherwise. Prefer a real database path, H2 or PostgreSQL, to validate JDBC behaviour.

**Ask first**, when the task or its spec does not already say so: a new or upgraded dependency, a breaking change of a published API or a serialized format, a change of how a release is built or published, a licence change; here also a change of a public Scala or Java signature, of DSL behaviour or of a default. Others depend on these, and a published version cannot be taken back. With no one to answer, leave that part undone and say so in the answer.

**Never:** mock a database, driver or connection pool where a real integration path exists; write explanatory comments inside function, method, or test bodies (comments are strictly for package/declaration documentation and mandatory tool directives); when changing code that holds such a comment, remove it and rework the code it excuses.

## Release

The maintainer releases from `galax-io/galaxio-sdlc-backlog` with `scripts/release.sh gatling-jdbc-plugin [vX.Y.Z]`; a patch is tagged on `release/X.Y.0` after a cherry-pick. This repository has no `release-build.yml`, so `scripts/release-build.sh`, the release of a business milestone, does not release it.

What a release publishes: the library on Maven Central and a GitHub Release, by `release.yml` on the tag `vX.Y.Z`, which runs `sbt clean compile test` first; its notes come from git-cliff (`cliff.toml`). Merging to `main` publishes nothing.

- The version comes from the tag (dynver).
- Tags only on `main` or `release/*`: `release.yml` rejects any other.
- Never delete a release tag once publishing has started (the registry deployment sticks), and never reuse a version number (Sonatype Central rejects it for good).
