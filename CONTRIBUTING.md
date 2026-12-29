# Contributing

## Development

```bash
# Check formatting
sbt scalafmtCheckAll scalafmtSbtCheck

# Format code
sbt scalafmtAll scalafmtSbt

# Lint (scalafix), rules in CODESTYLE.md; without --check it applies the fixes
sbt "scalafixAll --check"

# Compile
sbt clean compile

# Run all tests (PostgreSQL integration tests require Docker)
sbt test

# Run the example simulation on H2
sbt "Gatling / testOnly org.galaxio.performance.jdbc.test.DebugTest"

# Check binary compatibility, the API docs and the coverage floors
sbt mimaReportBinaryIssues
sbt doc
sbt coverage "Gatling / testOnly org.galaxio.performance.jdbc.test.DebugTest" test coverageReport coverageOff

# Run the shell suites
rc=0; for t in scripts/*_test.sh .githooks/*_test.sh; do bash "$t" || rc=1; done; [ "$rc" = 0 ]
```

Turn the hooks on once per clone: `brew install lefthook sbt ktlint shfmt`, then `scripts/install-hooks.sh`. The commit hook runs the jobs of `lefthook.yml`, and CI checks the same.
