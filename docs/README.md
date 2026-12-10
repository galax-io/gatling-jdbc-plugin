# Gatling JDBC Plugin Documentation

Documentation for `galax-io/gatling-jdbc-plugin`, structured around the four Diátaxis modes of reading: learning by doing, solving specific load-testing tasks, looking up exact API contracts, and understanding runtime behavior.

## Learning and getting started

Follow a linear, single-language walkthrough to configure a connection pool, execute SQL actions, and read a passing Gatling report.

- [Tutorials](tutorials/README.md) — Step-by-step lessons for Scala, Java, and Kotlin simulations.

## Task-oriented guides

Reach for these guides while authoring or tuning real load-test scenarios.

- [How-to guides](how-to/README.md) — Practical recipes for parameterized queries and checks, atomic batches and transactions, stored procedures with `OUT` parameters, and pool/timeout/logging configuration.

## Technical reference

Look up exact DSL signatures, builder chains, parameter type mappings, identifier rules, and release compatibility details.

- [Reference](reference/README.md) — Authoritative API, protocol, check, diagnostic, and version specifications derived from source.

## Architecture and design rationale

Read away from the keyboard to understand how the plugin executes blocking JDBC work inside Gatling and why specific safety guarantees exist.

- [Explanation](explanation/README.md) — Architectural context, what JDBC response time actually measures, and the reasoning behind pooling, transaction, and redaction constraints.
