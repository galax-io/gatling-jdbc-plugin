# Build a JDBC load test in Kotlin

In this tutorial we will assemble a Kotlin Gatling simulation that configures an H2 connection pool, inserts a row, and runs a row-capped query check.

## 1. Add the plugin and JDBC driver dependencies

In a Gradle Kotlin DSL Gatling project targeting Java 17+ and Gatling 3.13.5, we add `gatling-jdbc-plugin` and the H2 driver to `build.gradle.kts` (replace `<version>` with the plugin release version):

```kotlin
dependencies {
    gatling("org.galaxio:gatling-jdbc-plugin_2.13:<version>")
    gatling("com.h2database:h2:2.5.252")
}
```

## 2. Configure the JDBC protocol

Create `KtJdbcProtocol.kt` using `DB()` from `org.galaxio.gatling.javaapi.JdbcDsl`:

```kotlin
package org.galaxio.gatling.jdbc.test

import org.galaxio.gatling.javaapi.JdbcDsl.DB
import org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilder

object KtJdbcProtocol {
    var dataBase: JdbcProtocolBuilder =
        DB()
            .url("jdbc:h2:mem:test")
            .username("sa")
            .password("")
            .maximumPoolSize(23)
            .protocolBuilder()
}
```

## 3. Define the SQL actions

Create `KtJdbcActions.kt` with table setup, insert, and a `maxRows`-bounded query check:

```kotlin
package org.galaxio.gatling.jdbc.test.cases

import org.galaxio.gatling.javaapi.JdbcDsl.*
import org.galaxio.gatling.javaapi.actions.DBInsertActionBuilder
import org.galaxio.gatling.javaapi.actions.QueryActionBuilder
import org.galaxio.gatling.javaapi.actions.RawSqlActionBuilder
import org.galaxio.gatling.javaapi.check.simpleCheckType

object KtJdbcActions {
    fun createTable(): RawSqlActionBuilder =
        jdbc("Create table")
            .rawSql("CREATE TABLE TEST_TABLE (ID INT PRIMARY KEY, NAME VARCHAR(64))")

    fun insertTest(): DBInsertActionBuilder =
        jdbc("INSERT TEST")
            .insertInto("TEST_TABLE", "id", "name")
            .values(mapOf("id" to 2, "name" to "Test3"))

    fun selectWithRowCap(): QueryActionBuilder =
        jdbc("SELECT CAPPED")
            .queryP("SELECT * FROM TEST_TABLE WHERE ID = {id}")
            .params(mapOf("id" to 2))
            .maxRows(100)
            .check(
                simpleCheck(simpleCheckType.NonEmpty),
                allResults().saveAs("R"),
            )
}
```

Notice that `mapOf("id" to 2)` preserves `2` as an `Integer` through `Utils.getSeq` so JDBC binds it with `setInt` rather than as text.

## 4. Wire the simulation

Create `KtJdbcDebugTest.kt` to execute the scenario with `KtJdbcProtocol.dataBase`:

```kotlin
package org.galaxio.gatling.jdbc.test

import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.OpenInjectionStep.atOnceUsers
import io.gatling.javaapi.core.Simulation
import org.galaxio.gatling.jdbc.test.cases.KtJdbcActions

class KtJdbcDebugTest : Simulation() {
    private val scn =
        scenario("JDBC scenario")
            .exec(KtJdbcActions.createTable())
            .exec(KtJdbcActions.insertTest())
            .exec(KtJdbcActions.selectWithRowCap())

    init {
        setUp(
            scn.injectOpen(atOnceUsers(1)),
        ).protocols(KtJdbcProtocol.dataBase)
    }
}
```

## 5. Run the simulation

Run the simulation using your Gradle Gatling task:

```bash
./gradlew gatlingRun --simulation org.galaxio.gatling.jdbc.test.KtJdbcDebugTest
```

Gatling executes `Create table`, `INSERT TEST`, and `SELECT CAPPED`, reports all three requests as `OK`, and writes the HTML report under `build/reports/gatling/`.

For the full Kotlin example suite in this repository, see [KtJdbcDebugTest.kt](../../src/test/kotlin/org/galaxio/performance/jdbc/test/KtJdbcDebugTest.kt), [KtJdbcBasicSimulation.kt](../../src/test/kotlin/org/galaxio/performance/jdbc/test/scenarios/KtJdbcBasicSimulation.kt), and [KtJdbcActions.kt](../../src/test/kotlin/org/galaxio/performance/jdbc/test/cases/KtJdbcActions.kt).

## Next steps

- Review all Kotlin-compatible `javaapi` signatures in [Java and Kotlin API Reference](../reference/java-kotlin-api.md).
- Learn what each reported request's response time includes in [About JDBC response time measurement](../explanation/response-time-measurement.md).
