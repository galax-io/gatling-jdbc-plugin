# Build a JDBC load test in Java

In this tutorial we will assemble a complete Java Gatling simulation that configures an H2 connection pool, creates a table, inserts a row, and asserts query results.

## 1. Add the plugin and JDBC driver dependencies

In a Gradle Kotlin DSL Gatling project targeting Java 17+ and Gatling 3.13.5, we add `gatling-jdbc-plugin` and the H2 driver to `build.gradle.kts` (replace `<version>` with the plugin release version):

```kotlin
dependencies {
    gatling("org.galaxio:gatling-jdbc-plugin_2.13:<version>")
    gatling("com.h2database:h2:2.5.252")
}
```

The plugin does not bundle database drivers, so we declare H2 explicitly.

## 2. Configure the JDBC protocol

Create a protocol holder class `JdbcProtocol.java` using `DB()` from `org.galaxio.gatling.javaapi.JdbcDsl`:

```java
package org.galaxio.performance.jdbc.test;

import org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilder;

import static org.galaxio.gatling.javaapi.JdbcDsl.DB;

public class JdbcProtocol {
    public static JdbcProtocolBuilder dataBase = DB()
            .url("jdbc:h2:mem:test")
            .username("sa")
            .password("")
            .maximumPoolSize(23)
            .protocolBuilder();
}
```

Notice that we finish the chain with `.protocolBuilder()` so Gatling receives a `ProtocolBuilder` instance.

## 3. Define the SQL actions

Create `JdbcActions.java` with static builders for schema creation, insert, and parameterized select:

```java
package org.galaxio.performance.jdbc.test.cases;

import org.galaxio.gatling.javaapi.actions.DBInsertActionBuilder;
import org.galaxio.gatling.javaapi.actions.QueryActionBuilder;
import org.galaxio.gatling.javaapi.actions.RawSqlActionBuilder;
import org.galaxio.gatling.javaapi.check.simpleCheckType;

import java.util.Map;

import static org.galaxio.gatling.javaapi.JdbcDsl.*;

public class JdbcActions {
    public static RawSqlActionBuilder createTable() {
        return jdbc("Create table")
                .rawSql("CREATE TABLE TEST_TABLE (ID INT PRIMARY KEY, NAME VARCHAR(64))");
    }

    public static DBInsertActionBuilder insertTest() {
        return jdbc("INSERT TEST")
                .insertInto("TEST_TABLE", "id", "name")
                .values(Map.of("id", 2, "name", "Test3"));
    }

    public static QueryActionBuilder selectTest() {
        return jdbc("SELECT TEST")
                .queryP("SELECT * FROM TEST_TABLE WHERE ID = {id}")
                .params(Map.of("id", 2))
                .check(
                        simpleCheck(simpleCheckType.NonEmpty),
                        allResults().saveAs("R")
                );
    }
}
```

Notice that `.check(...)` is chained directly onto `.params(...)` because `QueryActionBuilder.check(...)` returns a new immutable builder (see [About connection pooling, transactions, and safety design](../explanation/pool-transactions-and-concurrency.md)).

## 4. Wire the scenario and simulation

Create `JdbcDebugTest.java` combining the scenario steps with `JdbcProtocol.dataBase`:

```java
package org.galaxio.performance.jdbc.test;

import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Simulation;
import org.galaxio.performance.jdbc.test.cases.JdbcActions;

import static io.gatling.javaapi.core.CoreDsl.*;

public class JdbcDebugTest extends Simulation {
    private final ScenarioBuilder scn = scenario("JDBC scenario")
            .exec(JdbcActions.createTable())
            .exec(JdbcActions.insertTest())
            .exec(JdbcActions.selectTest());

    {
        setUp(
                scn.injectOpen(atOnceUsers(1))
        ).protocols(JdbcProtocol.dataBase);
    }
}
```

Notice that `.protocols(JdbcProtocol.dataBase)` is called on `setUp(...)`.

## 5. Run the simulation

Run the simulation using your Gradle Gatling task:

```bash
./gradlew gatlingRun --simulation org.galaxio.performance.jdbc.test.JdbcDebugTest
```

Gatling executes the three requests (`Create table`, `INSERT TEST`, `SELECT TEST`), reports all three as `OK`, and writes the HTML summary report under `build/reports/gatling/`.

For a full working Java example in this repository, see [JdbcDebugTest.java](../../src/test/java/org/galaxio/performance/jdbc/test/JdbcDebugTest.java), [JdbcBasicSimulation.java](../../src/test/java/org/galaxio/performance/jdbc/test/scenarios/JdbcBasicSimulation.java), and [JdbcActions.java](../../src/test/java/org/galaxio/performance/jdbc/test/cases/JdbcActions.java).

## Next steps

- Review all Java facade signatures in [Java and Kotlin API Reference](../reference/java-kotlin-api.md).
- Learn how to group writes atomically in [How to group multi-step writes into atomic database transactions](../how-to/use-batch-and-transactions.md).
