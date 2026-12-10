# Run a JDBC load test in Scala

In this tutorial we will run a working Scala JDBC simulation against an in-memory H2 database and inspect the resulting Gatling report.

## 1. Check the prerequisites

We need Java 17 or newer and `sbt` installed on our machine. From the repository root, let us confirm both tools are available:

```bash
java -version
sbt --version
```

The output should report Java 17+ and `sbt` `2.0.12`.

## 2. Inspect the protocol definition

Open [package.scala](../../src/test/scala/org/galaxio/performance/jdbc/test/package.scala). Notice how we declare `dataBase` using `DB`:

```scala
val dataBase: JdbcProtocolBuilder = DB
  .url("jdbc:h2:mem:test")
  .username("sa")
  .password("")
  .maximumPoolSize(23)
  .connectionTimeout(2.minute)
```

We use `jdbc:h2:mem:test` so the database starts inside the JVM with no external setup; the plugin manages the connection pool through HikariCP (see [About the architecture](../explanation/architecture.md)).

## 3. Inspect the simulation steps

Open [Actions.scala](../../src/test/scala/org/galaxio/performance/jdbc/test/cases/Actions.scala) and [BasicSimulation.scala](../../src/test/scala/org/galaxio/performance/jdbc/test/scenarios/BasicSimulation.scala). Notice the sequence of actions our single virtual user runs:

1. `createTable()` calls `jdbc("Create Table").rawSql(...)` to create `TEST_TABLE` and `TT`.
2. `insertTest()` inserts a row with `insertInto("TEST_TABLE", Columns("ID", "NAME")).values("ID" -> "#{i}", "NAME" -> "Test3")`.
3. `selectTest` queries that row with `queryP("SELECT * FROM TEST_TABLE WHERE ID = {id}").params("id" -> 1)` and checks `simpleCheck(_.nonEmpty)` alongside `allResults.saveAs("R")`.
4. `batchTest` inserts and updates rows atomically inside `jdbc("Batch records").batch(...)`.

In [DebugTest.scala](../../src/test/scala/org/galaxio/performance/jdbc/test/DebugTest.scala), we attach `dataBase` to the Gatling simulation setup and assert zero failed requests:

```scala
setUp(
  BasicSimulation().inject(atOnceUsers(1)),
).protocols(dataBase)
  .maxDuration(60)
  .assertions(
    global.failedRequests.percent.is(0.0),
  )
```

## 4. Run the simulation

Run the simulation from the repository root:

```bash
sbt "Gatling / testOnly org.galaxio.performance.jdbc.test.DebugTest"
```

Wait for `sbt` to compile and execute the scenario. We will notice the saved session lists printed to standard output, followed by the Gatling summary table:

```text
---- Requests -----------------------------------------------------------------------|---Total---|-----OK----|----KO----
> Global                                                                             |        13 |        13 |         0
> Create Table                                                                       |         1 |         1 |         0
> Procedure create                                                                   |         1 |         1 |         0
> INSERT TEST                                                                        |         2 |         2 |         0
> CALL PROCEDURE TEST                                                                |         2 |         2 |         0
> SELECT TEST                                                                        |         2 |         2 |         0
> Batch records                                                                      |         1 |         1 |         0
> select tt                                                                          |         1 |         1 |         0
> SELECT SOME                                                                        |         1 |         1 |         0
> SELECT TEST_TABLE AFTER BATCH                                                      |         1 |         1 |         0
> SELECT TT AFTER BATCH                                                              |         1 |         1 |         0
```

At the end of the output, Gatling confirms all 13 requests passed and prints the path to the generated HTML report:

```text
Global: percentage of failed events is 0.0 : true (actual : 0.0)
[info] Simulation DebugTest successful.
```

If the assertion fails, check that no prior build errors occurred and that Java 17+ is active on `PATH`.

## Next steps

- Learn how to write parameterized queries and checks for your own tables in [How to query data safely and assert results under load](../how-to/run-parameterized-queries-and-checks.md).
- Explore all Scala DSL methods in [Scala DSL Reference](../reference/scala-dsl.md).
