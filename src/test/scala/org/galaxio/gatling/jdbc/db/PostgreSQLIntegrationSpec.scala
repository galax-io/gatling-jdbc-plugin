package org.galaxio.gatling.jdbc.db

import com.zaxxer.hikari.{HikariConfig, HikariDataSource}
import io.gatling.commons.validation.Success
import io.gatling.core.action.builder.ActionBuilder
import io.gatling.core.session.{Expression, Session}
import org.galaxio.gatling.jdbc.actions.JdbcActionSpecFixture
import org.galaxio.gatling.jdbc.actions.actions.DBBaseAction
import org.scalatest.BeforeAndAfterAll
import org.scalatest.TryValues.convertTryToSuccessOrFailure
import org.scalatest.flatspec.AsyncFlatSpec
import org.scalatest.matchers.should.Matchers
import org.testcontainers.containers.PostgreSQLContainer

import java.sql.{SQLException, Types}
import java.util.concurrent.Executors
import scala.concurrent.{Await, Future}
import scala.concurrent.duration.DurationInt
import scala.util.Failure

class PostgreSQLIntegrationSpec extends AsyncFlatSpec with Matchers with BeforeAndAfterAll with JdbcActionSpecFixture {

  private val postgres: PostgreSQLContainer[_] = new PostgreSQLContainer("postgres:16-alpine")
  private var dataSource: HikariDataSource     = _
  private var client: JDBCClient               = _
  private val threadPool                       = Executors.newFixedThreadPool(8)

  override def beforeAll(): Unit = {
    postgres.start()

    val cfg = new HikariConfig()
    cfg.setJdbcUrl(postgres.getJdbcUrl)
    cfg.setUsername(postgres.getUsername)
    cfg.setPassword(postgres.getPassword)
    cfg.setMaximumPoolSize(10)
    dataSource = new HikariDataSource(cfg)
    client = JDBCClient(dataSource, threadPool)

    Await.result(
      client.executeRaw("CREATE TABLE items (id SERIAL PRIMARY KEY, name VARCHAR(100))") { result =>
        result.success.value shouldBe false
      },
      10.seconds,
    )

    Seq(
      "CREATE PROCEDURE out_proc(a int, OUT o int) LANGUAGE plpgsql AS $$ BEGIN o := a + 1; END $$",
      "CREATE PROCEDURE only_out(OUT answer int) LANGUAGE plpgsql AS $$ BEGIN answer := 42; END $$",
      "CREATE FUNCTION out_both(a int, b text, OUT doubled int, OUT label text) LANGUAGE plpgsql AS " +
        "$$ BEGIN doubled := a * 2; label := 'label-' || b; END $$",
      "CREATE FUNCTION out_only(OUT answer int, OUT note text) LANGUAGE plpgsql AS " +
        "$$ BEGIN answer := 42; note := 'forty-two'; END $$",
      "CREATE FUNCTION ret(a int) RETURNS int LANGUAGE sql AS $$ SELECT a + 100 $$",
      "CREATE PROCEDURE ordered(a int, b int, OUT diff int, OUT mix int) LANGUAGE plpgsql AS " +
        "$$ BEGIN diff := a - b; mix := 10 * a + b; END $$",
      "CREATE TABLE in_only_log (a int, b text)",
      "CREATE PROCEDURE in_only(a int, b text) LANGUAGE sql AS $$ INSERT INTO in_only_log VALUES (a, b) $$",
    ).foreach { ddl =>
      Await.result(client.executeRaw(ddl)(_.success.value), 10.seconds)
    }
  }

  override def afterAll(): Unit = {
    client.close()
    postgres.stop()
    super.afterAll()
  }

  private def literal(value: Any): Expression[Any] = _ => Success(value)

  private def text(value: String): Expression[String] = _ => Success(value)

  private def dsl(requestName: String): DBBaseAction = DBBaseAction(_ => Success(requestName))

  /** Runs the action of `builder` on its own pool against the container and returns the session the next action receives. */
  private def run(builder: ActionBuilder): Session = {
    val cfg     = new HikariConfig()
    cfg.setJdbcUrl(postgres.getJdbcUrl)
    cfg.setUsername(postgres.getUsername)
    cfg.setPassword(postgres.getPassword)
    cfg.setMaximumPoolSize(2)
    val tc      = buildTestContextWithClient(JDBCClient(new HikariDataSource(cfg), Executors.newFixedThreadPool(2)), config)
    val capture = new CaptureAction()

    try {
      builder.build(tc.ctx, capture) ! freshSession()
      capture.awaitCapture(30) shouldBe true
      capture.capturedSession
    } finally {
      tc.close()
    }
  }

  "JDBCClient" should "execute a raw DDL statement successfully" in {
    client.executeRaw("CREATE TABLE IF NOT EXISTS raw_test (id INT)") { result =>
      result.success.value shouldBe false
    }
  }

  it should "insert a row via executeUpdate" in {
    client.executeUpdate("INSERT INTO items (name) VALUES ({name})", Seq("name" -> StrParam("alice"))) { result =>
      result.success.value shouldBe 1
    }
  }

  it should "select inserted rows via executeSelect" in {
    client
      .executeUpdate("INSERT INTO items (name) VALUES ({name})", Seq("name" -> StrParam("bob"))) { result =>
        result.success.value shouldBe 1
      }
      .flatMap(_ =>
        client.executeSelect("SELECT name FROM items WHERE name = {name}", Seq("name" -> StrParam("bob"))) { result =>
          val rows = result.success.value

          rows should not be empty
          rows.head("name") shouldBe "bob"
        },
      )
  }

  it should "execute batch inserts and return row counts" in {
    val queries = Seq(
      SQL("INSERT INTO items (name) VALUES ({n})").withParams("n" -> StrParam("batch1")),
      SQL("INSERT INTO items (name) VALUES ({n})").withParams("n" -> StrParam("batch2")),
      SQL("INSERT INTO items (name) VALUES ({n})").withParams("n" -> StrParam("batch3")),
    )

    client.batch(queries) { result =>
      result.success.value shouldBe Array(1, 1, 1)
    }
  }

  it should "propagate SQLException for invalid SQL" in {
    client.executeRaw("THIS IS NOT VALID SQL !!!") { result =>
      result shouldBe a[Failure[_]]
    }
  }

  it should "propagate exception when connecting to an unavailable host" in {
    val badCfg    = new HikariConfig()
    badCfg.setJdbcUrl("jdbc:postgresql://127.0.0.1:1/nonexistent")
    badCfg.setUsername("u")
    badCfg.setPassword("p")
    badCfg.setConnectionTimeout(1000)
    badCfg.setMaximumPoolSize(1)
    // Disable fail-fast so the constructor doesn't throw — error surfaces via the async callback instead
    badCfg.setInitializationFailTimeout(-1)
    val badSource = new HikariDataSource(badCfg)
    val badClient = JDBCClient(badSource, Executors.newFixedThreadPool(1))

    badClient
      .executeRaw("SELECT 1") { result =>
        result shouldBe a[Failure[_]]
      }
      .andThen(_ => badClient.close())
  }

  it should "complete a slow query and return a result" in {
    val start = System.currentTimeMillis()

    client.executeRaw("SELECT pg_sleep(0.5)") { result =>
      val elapsed = System.currentTimeMillis() - start

      result.success.value shouldBe true
      elapsed should be >= 500L
    }
  }

  it should "propagate exception when server statement_timeout fires" in {
    val cfg = new HikariConfig()
    cfg.setJdbcUrl(postgres.getJdbcUrl)
    cfg.setUsername(postgres.getUsername)
    cfg.setPassword(postgres.getPassword)
    cfg.setMaximumPoolSize(2)
    cfg.setConnectionInitSql("SET statement_timeout = '200ms'")
    val ds  = new HikariDataSource(cfg)
    val c   = JDBCClient(ds, Executors.newFixedThreadPool(2))

    c.executeRaw("SELECT pg_sleep(1)") { result =>
      result shouldBe a[Failure[_]]
    }.andThen(_ => c.close())
  }

  it should "run concurrent queries without failures" in {
    val n          = 20
    val concPool   = Executors.newFixedThreadPool(n)
    val concClient = JDBCClient(dataSource, concPool)

    Future.sequence {
      (1 to n).map { i =>
        concClient.executeRaw(s"SELECT $i") { result =>
          result.success.value shouldBe true
        }
      }
    }.map { results =>
      results should have length n
    }.andThen { case _ =>
      concPool.shutdown()
    }
  }

  it should "return connections to pool after successful query" in {
    client
      .executeRaw("SELECT 1") { result =>
        result.success.value shouldBe true
      }
      .map { _ =>
        Thread.sleep(200)
        dataSource.getHikariPoolMXBean.getActiveConnections shouldBe 0
      }
  }

  it should "return connections to pool after failed query" in {
    client
      .executeRaw("INVALID SQL") { result =>
        result shouldBe a[Failure[_]]
      }
      .map { _ =>
        Thread.sleep(200)
        dataSource.getHikariPoolMXBean.getActiveConnections shouldBe 0
      }
  }

  // Regression for issue #122 (US2): result keys are the labels as written in the query.
  // PostgreSQL lower-cases unquoted labels; quoted labels stay verbatim.
  it should "key aliased columns by the alias with PostgreSQL case rules" in {
    client
      .executeUpdate("INSERT INTO items (name) VALUES ({name})", Seq("name" -> StrParam("label_case"))) { result =>
        result.success.value shouldBe 1
      }
      .flatMap { _ =>
        client.executeSelect(
          """SELECT name AS customer_name, name AS "MixedCase" FROM items WHERE name = {name}""",
          Seq("name" -> StrParam("label_case")),
        ) { result =>
          val rows = result.success.value

          rows should have size 1
          rows.head.keySet shouldBe Set("customer_name", "MixedCase")
          rows.head("customer_name") shouldBe "label_case"
          rows.head("MixedCase") shouldBe "label_case"
        }
      }
  }

  // Regression for issue #86 (US4): the discard path's streaming mechanism exists FOR PostgreSQL —
  // a plugin-managed read transaction + forward-only cursor + fetch size is the only way pgjdbc streams.
  // Prove the drain completes, counts correctly, and the transaction scope commits cleanly on a real PG.
  it should "drain a large result via the discard path without retaining rows" in {
    client.executeSelectDiscard("SELECT gs FROM generate_series(1, 100000) AS gs", Seq.empty, None) { result =>
      result.success.value shouldBe 100000L
    }
  }

  it should "enforce the maxRows cap on the discard path" in {
    client.executeSelectDiscard("SELECT gs FROM generate_series(1, 11) AS gs", Seq.empty, Some(10)) { result =>
      result.failure.exception.getMessage should include("maxRows")
    }
  }

  // Regression for issue #87 (US5): PostgreSQL bytea/text/xml values must be fully readable after the
  // operation completes. PG carries the XML assertion — its SQLXML value is a live locator, H2's support is weak.
  it should "detach bytea, text and xml values so checks read them after completion" in {
    client
      .executeRaw("CREATE TABLE IF NOT EXISTS lob_items (id INT PRIMARY KEY, b bytea, t text, x xml)") { result =>
        result.success.value shouldBe false
      }
      .flatMap { _ =>
        client.executeRaw(
          """INSERT INTO lob_items VALUES (1, '\xdeadbeef', 'text-content', '<a>1</a>'::xml)
            |ON CONFLICT (id) DO NOTHING""".stripMargin,
        ) { result =>
          result.success.value shouldBe false
        }
      }
      .flatMap { _ =>
        client.executeSelect("SELECT b, t, x FROM lob_items WHERE id = {id}", Seq("id" -> IntParam(1))) { result =>
          val row = result.success.value.head

          row("b").asInstanceOf[Array[Byte]] shouldBe Array(0xde, 0xad, 0xbe, 0xef).map(_.toByte)
          row("t") shouldBe "text-content"
          row("x") shouldBe "<a>1</a>"
        }
      }
  }

  it should "round-trip uuid, numeric, timestamp, date and time values with their JVM types" in {
    val id                          = java.util.UUID.fromString("550e8400-e29b-41d4-a716-446655440000")
    val num                         = new java.math.BigDecimal("9007199254740993.123456")
    val ts                          = java.sql.Timestamp.valueOf("2026-11-17 12:34:56.123456")
    val date                        = java.sql.Date.valueOf("2026-11-17")
    val time                        = java.sql.Time.valueOf("12:34:56")
    def params(m: Map[String, Any]) = SQL("").withParamsMap(m).params
    client
      .executeRaw("CREATE TABLE typed_items (u uuid, n numeric(26,6), ts timestamp(6), d date, t time)")(_.success.value)
      .flatMap(_ =>
        client.executeUpdate(
          "INSERT INTO typed_items VALUES ({u},{n},{ts},{d},{t})",
          params(Map("u" -> id, "n" -> num, "ts" -> ts, "d" -> date, "t" -> time)),
        )(_.success.value shouldBe 1),
      )
      .flatMap(_ =>
        client.executeSelect(
          "SELECT u, n, ts, d, t FROM typed_items WHERE u = {u} AND {u} = u",
          params(Map("u" -> id)),
        ) { result =>
          val row = result.success.value.head
          row("u") shouldBe id
          row("n") shouldBe num
          row("ts") shouldBe ts
          row("d") shouldBe date
          row("t") shouldBe time
        },
      )
  }

  // Regression for issue #120: under concurrent load every multi-param insert must write
  // exactly the values declared for it — no swapped or corrupted bindings between users.
  it should "bind every parameter of concurrent multi-param inserts exactly to its declared value" in {
    val n = 50

    client
      .executeRaw(
        """CREATE TABLE IF NOT EXISTS conc_items (
          |  id   INT PRIMARY KEY,
          |  name VARCHAR(100),
          |  flag BOOLEAN,
          |  val  DOUBLE PRECISION
          |)""".stripMargin,
      ) { result =>
        result.success.value shouldBe false
      }
      .flatMap { _ =>
        Future.sequence {
          (1 to n).map { i =>
            client.executeUpdate(
              "INSERT INTO conc_items (id, name, flag, val) VALUES ({id},{name},{flag},{val})",
              Seq(
                "id"   -> IntParam(i),
                "name" -> StrParam(s"row-$i"),
                "flag" -> BooleanParam(i % 2 == 0),
                "val"  -> DoubleParam(i * 1.5),
              ),
            ) { result =>
              result.success.value shouldBe 1
            }
          }
        }
      }
      .flatMap { _ =>
        client.executeSelect("SELECT id, name, flag, val FROM conc_items", Seq.empty) { result =>
          val rows = result.success.value
          rows should have size n.toLong

          rows.foreach { row =>
            val id = row("id").asInstanceOf[Number].intValue()
            row("name") shouldBe s"row-$id"
            row("flag") shouldBe (id % 2 == 0)
            row("val") shouldBe id * 1.5
          }
          succeed
        }
      }
  }

  "call" should "return the OUT value of a procedure with IN and OUT parameters" in {
    val session = run(dsl("call out_proc").call(text("out_proc")).params("a" -> literal(1)).outParams("o" -> Types.INTEGER))

    session.isFailed shouldBe false
    session.attributes("o") shouldBe 2
  }

  it should "call a procedure with OUT parameters only" in {
    val session = run(dsl("call only_out").call(text("only_out")).params().outParams("answer" -> Types.INTEGER))

    session.isFailed shouldBe false
    session.attributes("answer") shouldBe 42
  }

  it should "keep calling a procedure with IN parameters only through CALL" in {
    val session = run(dsl("call in_only").call(text("in_only")).params("a" -> literal(7), "b" -> literal("seven")))

    session.isFailed shouldBe false
    client.executeSelect("SELECT a, b FROM in_only_log WHERE a = {a}", Seq("a" -> IntParam(7))) { result =>
      result.success.value.map(row => row("b")) shouldBe List("seven")
    }
  }

  "rawCall" should "return the OUT values of a function with IN and OUT parameters" in {
    val session = run(
      dsl("rawCall out_both")
        .rawCall(text("{call out_both({a}, {b}, {doubled}, {label})}"))
        .params("a" -> literal(21), "b" -> literal("x"))
        .outParams("doubled" -> Types.INTEGER, "label" -> Types.VARCHAR),
    )

    session.isFailed shouldBe false
    session.attributes("doubled") shouldBe 42
    session.attributes("label") shouldBe "label-x"
  }

  it should "return the OUT values of a function with OUT parameters only" in {
    val session = run(
      dsl("rawCall out_only")
        .rawCall(text("{call out_only({answer}, {note})}"))
        .outParams("answer" -> Types.INTEGER, "note" -> Types.VARCHAR),
    )

    session.isFailed shouldBe false
    session.attributes("answer") shouldBe 42
    session.attributes("note") shouldBe "forty-two"
  }

  it should "return the value of a function under the name given to it" in {
    val session = run(
      dsl("rawCall ret")
        .rawCall(text("{ {r} = call ret({a}) }"))
        .params("a" -> literal(5))
        .outParams("r" -> Types.INTEGER),
    )

    session.isFailed shouldBe false
    session.attributes("r") shouldBe 105
  }

  it should "return the same OUT values through the Java facade with Map.of" in {
    val session = run(
      new org.galaxio.gatling.javaapi.actions.DBBaseAction(dsl("rawCall out_both facade"))
        .rawCall("{call out_both({a}, {b}, {doubled}, {label})}")
        .params(java.util.Map.of[String, Object]("a", Int.box(21), "b", "x"))
        .outParams(java.util.Map.of[String, Integer]("doubled", Types.INTEGER, "label", Types.VARCHAR))
        .asScala(),
    )

    session.isFailed shouldBe false
    session.attributes("doubled") shouldBe 42
    session.attributes("label") shouldBe "label-x"
  }

  it should "execute a call that has no OUT parameters" in {
    val session = run(
      dsl("rawCall in_only")
        .rawCall(text("CALL in_only({a}, {b})"))
        .params("a" -> literal(8), "b" -> literal("eight")),
    )

    session.isFailed shouldBe false
    client.executeSelect("SELECT a, b FROM in_only_log WHERE a = {a}", Seq("a" -> IntParam(8))) { result =>
      result.success.value.map(row => row("b")) shouldBe List("eight")
    }
  }

  it should "stop a call that runs longer than the query timeout" in {
    val cfg    = new HikariConfig()
    cfg.setJdbcUrl(postgres.getJdbcUrl)
    cfg.setUsername(postgres.getUsername)
    cfg.setPassword(postgres.getPassword)
    cfg.setMaximumPoolSize(1)
    val timed  = JDBCClient(new HikariDataSource(cfg), Executors.newFixedThreadPool(1), Some(1.second))
    val result = timed.rawCall("{call pg_sleep(5)}", Seq.empty, Seq.empty)(identity)

    result.map { outcome =>
      outcome.failure.exception shouldBe a[SQLException]
      outcome.failure.exception.asInstanceOf[SQLException].getSQLState shouldBe "57014" // query_canceled
    }.andThen { case _ => timed.close() }
  }

  "the chain of the Java call" should "bind the IN and OUT parameters in the order of the chain" in {
    val session = run(
      new org.galaxio.gatling.javaapi.actions.DBBaseAction(dsl("call ordered"))
        .call("ordered")
        .param("a", 5)
        .param("b", 2)
        .outParam("diff", Types.INTEGER)
        .outParam("mix", Types.INTEGER)
        .asScala(),
    )

    session.isFailed shouldBe false
    session.attributes("diff") shouldBe 3
    session.attributes("mix") shouldBe 52
  }
}
