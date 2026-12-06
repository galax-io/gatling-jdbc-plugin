---
detected_at: d7ce125
ecosystems: [scala, shell]
default: scala
stacks:
  scala:
    cwd: .
    runner: scalatest
    single: null
    file: null
    suite: "sbt -batch test"
    watch: null
    coverage: 'sbt -batch coverage "Gatling / testOnly org.galaxio.performance.jdbc.test.DebugTest" test coverageReport coverageOff'
    mutation: null
    acceptance: 'sbt -batch "Gatling / testOnly org.galaxio.performance.jdbc.test.DebugTest"'
    property: null
    approval: null
    contract: null
    test_glob: "src/test/scala/**/*Spec.scala"
    exemplar:
      unit: src/test/scala/org/galaxio/gatling/jdbc/db/SqlIdentifierSpec.scala
      acceptance: src/test/scala/org/galaxio/performance/jdbc/test/DebugTest.scala
    helpers:
      - src/test/scala/io/gatling/core/GatlingTestSupport.scala
      - src/test/scala/org/galaxio/gatling/jdbc/actions/JdbcActionSpecFixture.scala
      - src/test/scala/org/galaxio/gatling/jdbc/actions/JdbcActionSpecSupport.scala
      - src/test/scala/org/galaxio/gatling/jdbc/db/testsupport/H2.scala
      - src/test/scala/org/galaxio/gatling/jdbc/db/testsupport/H2ClientSpecFixture.scala
      - src/test/scala/org/galaxio/gatling/jdbc/db/testsupport/CloseCountingDataSource.scala
      - src/test/scala/org/galaxio/gatling/jdbc/db/testsupport/FailingConnectionDataSource.scala
      - src/test/scala/org/galaxio/gatling/jdbc/db/testsupport/LogCapture.scala
      - src/test/scala/org/galaxio/gatling/jdbc/db/testsupport/RecordingStatementProxy.scala
      - src/test/scala/org/galaxio/gatling/jdbc/db/testsupport/RowReadCountingDataSource.scala
  shell:
    cwd: .
    runner: bash
    single: null
    file: "bash {file}"
    suite: "bash scripts/check-speckit_test.sh && bash .githooks/post-checkout_test.sh"
    watch: null
    coverage: null
    mutation: null
    acceptance: null
    property: null
    approval: null
    contract: null
    test_glob: "{scripts,.githooks}/*_test.sh"
    exemplar:
      unit: scripts/check-speckit_test.sh
    helpers: []
verified: [file, suite, coverage, acceptance]
suite_baseline: green
suite_seconds: 47
---

# TDD Stack Profile

## Conventions to match

### Scala (`scala`)

- Test suites live under `src/test/scala/org/galaxio/gatling/jdbc/` and end in `*Spec.scala` (`AnyFlatSpec` or `AsyncFlatSpec` with `org.scalatest.matchers.should.Matchers`).
- Pure unit and H2 specs follow `src/test/scala/org/galaxio/gatling/jdbc/db/SqlIdentifierSpec.scala` (unit) or `src/test/scala/org/galaxio/gatling/jdbc/actions/BatchWhereParamSpec.scala` (action with H2).
- Real PostgreSQL behavior is verified in `src/test/scala/org/galaxio/gatling/jdbc/db/PostgreSQLIntegrationSpec.scala` using `org.testcontainers.containers.PostgreSQLContainer`.
- Acceptance simulation `src/test/scala/org/galaxio/performance/jdbc/test/DebugTest.scala` exercises the full Gatling JDBC DSL against in-memory H2.
- Reuse shared fixtures and test doubles rather than hand-rolling new ones:
  - `src/test/scala/org/galaxio/gatling/jdbc/db/testsupport/H2.scala` and `H2ClientSpecFixture.scala` for direct `JDBCClient` H2 specs;
  - `src/test/scala/org/galaxio/gatling/jdbc/actions/JdbcActionSpecFixture.scala`, `JdbcActionSpecSupport.scala`, and `src/test/scala/io/gatling/core/GatlingTestSupport.scala` (`RecordingStatsEngine`, `makeScenarioContext`) for Gatling action specs;
  - `CloseCountingDataSource.scala`, `FailingConnectionDataSource.scala`, `RowReadCountingDataSource.scala`, `RecordingStatementProxy.scala`, and `LogCapture.scala` under `src/test/scala/org/galaxio/gatling/jdbc/db/testsupport/` for resource-release, fault-injection, statement-concurrency, and log-redaction assertions.
- Format Scala/sbt with `sbt scalafmtAll scalafmtSbt` before committing; CI enforces `sbt scalafmtCheckAll scalafmtSbtCheck`.

### Shell (`shell`)

- Shell tests live alongside their scripts as `scripts/check-speckit_test.sh` and `.githooks/post-checkout_test.sh`, running hermetically in temporary directories (`mktemp -d`).

## Notes and constraints

- `single: null` for Scala: `sbt -batch 'testOnly org.galaxio.gatling.jdbc.db.SqlIdentifierSpec -- -z "nonexistent_xyz_123"'` exits `0` with `Total number of tests run: 0` (`No tests were executed`).
- `file: null` for Scala: `sbt -batch "testOnly ..."` expects a Scala suite class name or wildcard (for example `sbt -batch "testOnly *SqlIdentifierSpec"`), not a filesystem `{file}` path (`No tests match the patterns`). Run a whole suite by class name instead.
- `sbt -batch test` ran 190 tests across 34 suites with sbt 2 disk cache hits (~33 s sbt time / ~47 s wall clock) and 225 tests across 38 suites uncached under scoverage; `PostgreSQLIntegrationSpec` requires a running Docker daemon.
- `sbt -batch "Gatling / testOnly org.galaxio.performance.jdbc.test.DebugTest"` runs the H2 Gatling acceptance simulation (`13 OK, 0 KO`, ~5 s sbt / ~10 s wall clock).
- `coverage` runs the exact CI gate via `sbt-scoverage` 2.4.4 (`coverageMinimumStmtTotal := 80`, `coverageMinimumBranchTotal := 82`, `coverageFailOnMinimum := true` in `build.sbt`): observed `stmt=[92.82%]`, `branch=[89.24%]` in ~28 s wall clock.
- `mutation: null`: no mutation-testing plugin is configured in `project/plugins.sbt` (ecosystem default: PIT / sbt-stryker); use deliberate-mutant spot checks during verification.
- `property: null`, `watch: null`, `approval: null`, `contract: null` (not configured/verified).
- CI notes (`ci.yml`): sbt 2 caches task results in `~/.cache/sbt`; run `sbt -batch clean test` when an uncached full run is needed.
- Shell scripts (`shell`) have no per-test filter (`single: null`); run each test script with `bash {file}`.
