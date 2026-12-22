# Run a JDBC load test in Scala

In this tutorial we will assemble a Scala Gatling simulation against an in-memory H2 database and inspect the resulting Gatling report.

## 1. Check prerequisites and add dependencies

We need Java 17 or newer and `sbt` installed on our machine. Confirm both tools are available:

```bash
java -version
sbt --version
```

The output should report Java 17+ and your installed `sbt` version.

In a Gatling `sbt` project (using `GatlingPlugin`), add `gatling-jdbc-plugin` and the H2 driver to `build.sbt` (replace `<version>` with the plugin release version):

```scala
libraryDependencies ++= Seq(
  "org.galaxio" %% "gatling-jdbc-plugin" % "<version>" % Test,
  "com.h2database" % "h2" % "2.5.252" % Test,
)
```

The plugin does not bundle vendor JDBC drivers, so we declare H2 explicitly.

## 2. Configure the JDBC protocol

Declare `dataBase` using `DB` from `org.galaxio.gatling.jdbc.Predef._`:

```scala
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilder

import scala.concurrent.duration._

val dataBase: JdbcProtocolBuilder = DB
  .url("jdbc:h2:mem:test")
  .username("sa")
  .password("")
  .maximumPoolSize(23)
  .connectionTimeout(2.minute)
```

We use `jdbc:h2:mem:test` so the database starts inside the JVM with no external setup; the plugin manages the connection pool through HikariCP (see [About the architecture](../explanation/architecture.md)).

## 3. Define the simulation steps

Create `JdbcSimulation.scala` under `src/test/scala/` with schema creation, an insert, a parameterized select with checks, and an atomic batch, then attach `dataBase` to `setUp(...)`:

```scala
import io.gatling.core.Predef._
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns

import java.util.concurrent.atomic.AtomicLong
import scala.concurrent.duration._

class JdbcSimulation extends Simulation {
  val dataBase = DB
    .url("jdbc:h2:mem:test")
    .username("sa")
    .password("")
    .maximumPoolSize(23)
    .connectionTimeout(2.minute)
    .protocolBuilder

  val counter = new AtomicLong(1)
  val feeder  = Iterator.continually(Map("i" -> counter.getAndIncrement()))

  val createTable =
    jdbc("Create Table")
      .rawSql("CREATE TABLE TEST_TABLE (ID INT PRIMARY KEY, NAME VARCHAR(64));")

  val insertTest =
    jdbc("INSERT TEST")
      .insertInto("TEST_TABLE", Columns("ID", "NAME"))
      .values("ID" -> "#{i}", "NAME" -> "Test3")

  val selectTest =
    jdbc("SELECT TEST")
      .queryP("SELECT * FROM TEST_TABLE WHERE ID = {id}")
      .params("id" -> 1)
      .check(
        simpleCheck(_.nonEmpty),
        allResults.saveAs("R"),
      )

  val batchTest =
    jdbc("Batch records").batch(
      insertInto("TEST_TABLE", Columns("ID", "NAME")).values("ID" -> 20, "NAME" -> "Test 20"),
      update("TEST_TABLE").set("NAME" -> "Updated").where("ID = {id}", "id" -> 20),
    )

  val scn = scenario("JDBC scenario")
    .exec(createTable)
    .feed(feeder)
    .exec(insertTest)
    .exec(selectTest)
    .exec(batchTest)

  setUp(
    scn.inject(atOnceUsers(1)),
  ).protocols(dataBase)
    .maxDuration(60)
    .assertions(
      global.failedRequests.percent.is(0.0),
    )
}
```

## 4. Run the simulation

Run the simulation from your project root:

```bash
sbt "Gatling / testOnly JdbcSimulation"
```

Wait for `sbt` to compile and execute the scenario. Gatling prints the request summary table and confirms zero failed requests:

```text
---- Requests -----------------------------------------------------------------------|---Total---|-----OK----|----KO----
> Global                                                                             |         4 |         4 |         0
> Create Table                                                                       |         1 |         1 |         0
> INSERT TEST                                                                        |         1 |         1 |         0
> SELECT TEST                                                                        |         1 |         1 |         0
> Batch records                                                                      |         1 |         1 |         0
```

At the end of the output, Gatling confirms all requests passed and prints the path to the generated HTML report:

```text
Global: percentage of failed events is 0.0 : true (actual : 0.0)
[info] Simulation JdbcSimulation successful.
```

If the assertion fails, check that no prior build errors occurred and that Java 17+ is active on `PATH`.

For a full working Scala example in this repository, see [package.scala](../../src/test/scala/org/galaxio/performance/jdbc/test/package.scala), [Actions.scala](../../src/test/scala/org/galaxio/performance/jdbc/test/cases/Actions.scala), and [BasicSimulation.scala](../../src/test/scala/org/galaxio/performance/jdbc/test/scenarios/BasicSimulation.scala).

## Next steps

- Learn how to write parameterized queries and checks for your own tables in [How to query data safely and assert results under load](../how-to/run-parameterized-queries-and-checks.md).
- Explore all Scala DSL methods in [Scala DSL Reference](../reference/scala-dsl.md).

## Next steps

- Learn how to write parameterized queries and checks for your own tables in [How to query data safely and assert results under load](../how-to/run-parameterized-queries-and-checks.md).
- Explore all Scala DSL methods in [Scala DSL Reference](../reference/scala-dsl.md).
