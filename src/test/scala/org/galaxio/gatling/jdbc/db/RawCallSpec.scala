package org.galaxio.gatling.jdbc.db

import com.zaxxer.hikari.HikariConfig
import io.gatling.commons.stats.KO
import io.gatling.commons.validation.Success
import io.gatling.core.session.Expression
import org.galaxio.gatling.jdbc.actions.JdbcActionSpecFixture
import org.galaxio.gatling.jdbc.actions.actions.DBBaseAction
import org.galaxio.gatling.jdbc.db.testsupport.{CallRecordingDataSource, H2}
import org.scalatest.LoneElement
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

import java.sql.Types
import java.util.concurrent.Executors
import scala.concurrent.Await
import scala.concurrent.duration.DurationInt
import scala.util.{Failure, Try}

/** `rawCall`: the text and the positions the driver receives, the forms of a call on H2, and the errors reported before the
  * database is reached (BCKLG-535).
  */
class RawCallSpec extends AnyFlatSpec with Matchers with LoneElement with JdbcActionSpecFixture {

  private def recordingSource(): CallRecordingDataSource =
    new CallRecordingDataSource(H2.config("raw_call_recording", 1))

  private def literal(value: Any): Expression[Any] = _ => Success(value)

  private def text(value: String): Expression[String] = _ => Success(value)

  private def rawCall(
      client: JDBCClient,
      call: String,
      params: Seq[(String, ParamVal)] = Seq.empty,
      outParams: Seq[(String, Int)] = Seq.empty,
  ): Try[Map[String, Any]] = {
    var result: Try[Map[String, Any]] = null
    Await.result(client.rawCall(call, params, outParams)(r => result = r), 10.seconds)
    result
  }

  "rawCall" should "hand the driver the text and the positions of every form of a call" in {
    val forms = Seq(
      ("{call f({a}, {o})}", "{call f( ?,  ?)}", Map("a" -> 1, "o" -> 2)),
      ("{ {r} = call f({a}, {o}) }", "{  ? = call f( ?,  ?) }", Map("r" -> 1, "a" -> 2, "o" -> 3)),
      ("  /* c */ {CALL f({a})}", "  /* c */ {CALL f( ?)}", Map("a" -> 1)),
      ("{call f('{x}', {a})}", "{call f('{x}',  ?)}", Map("a" -> 1)),
      ("CALL p({a}, {b})", "CALL p( ?,  ?)", Map("a" -> 1, "b" -> 2)),
      ("{res} = CALL f({a})", " ? = CALL f( ?)", Map("res" -> 1, "a" -> 2)),
    )

    forms.foreach { case (written, forDriver, positions) =>
      val source = recordingSource()
      val client = JDBCClient(source, Executors.newFixedThreadPool(1))
      try {
        val outNames = positions.keySet.filter(Set("o", "r", "res"))
        val result   = rawCall(
          client,
          written,
          params = positions.keySet.diff(outNames).toSeq.map(_ -> IntParam(1)),
          outParams = outNames.toSeq.map(_ -> Types.INTEGER),
        )

        result.isSuccess shouldBe true
        val recorded = source.recordedCalls.loneElement
        recorded.sql shouldBe forDriver
        recorded.bound.keySet shouldBe positions.removedAll(outNames).values.toSet
        recorded.registered.keySet shouldBe outNames.map(positions).toSet
        result.get shouldBe outNames.map(name => name -> positions(name)).toMap
      } finally client.close()
    }
  }

  it should "register and read the OUT values at their own positions when a return value comes first" in {
    val source = recordingSource()
    val client = JDBCClient(source, Executors.newFixedThreadPool(1))
    try {
      val result = rawCall(
        client,
        "{ {r} = call f({a}, {o}) }",
        params = Seq("a" -> IntParam(5)),
        outParams = Seq("r" -> Types.INTEGER, "o" -> Types.INTEGER),
      )

      result.get shouldBe Map("r" -> 1, "o" -> 3)
      val recorded = source.recordedCalls.loneElement
      recorded.registered shouldBe Map(1 -> Types.INTEGER, 3 -> Types.INTEGER)
      recorded.reads.sorted shouldBe List(1, 3)
      recorded.bound shouldBe Map(2 -> 5)
    } finally client.close()
  }

  it should "run the escape forms on H2" in {
    val tc = buildRealTestContext("raw_call_forms", 2, config)
    try {
      val abs = Seq("a" -> literal(-7))
      val run = (builder: io.gatling.core.action.builder.ActionBuilder) => {
        val capture = new CaptureAction()
        builder.build(tc.ctx, capture) ! freshSession()
        capture.awaitCapture() shouldBe true
        capture.capturedSession
      }

      val plain = run(DBBaseAction(text("abs")).rawCall(text("{call ABS({a})}")).params(abs: _*))
      plain.isFailed shouldBe false

      val returned = run(
        DBBaseAction(text("abs return"))
          .rawCall(text("{ {r} = call ABS({a}) }"))
          .params(abs: _*)
          .outParams("r" -> Types.INTEGER),
      )
      returned.isFailed shouldBe false
      returned.attributes("r") shouldBe 7

      run(DBBaseAction(text("rand")).rawCall(text("{call RAND()}"))).isFailed shouldBe false
    } finally tc.close()
  }

  it should "reject a mistake in the text before the database is reached" in {
    val cases = Seq[(String, Seq[(String, ParamVal)], Seq[(String, Int)], String)](
      ("{? = call f({a})}", Seq("a" -> IntParam(1)), Seq.empty, "{name}"),
      ("{call f({a}, {b})}", Seq("a" -> IntParam(1)), Seq.empty, "'b'"),
      ("{call f({a})}", Seq.empty, Seq.empty, "'a'"),
      ("{call f({a})}", Seq("a" -> IntParam(1)), Seq("o" -> Types.INTEGER), "not found in SQL placeholders: o"),
    )

    cases.foreach { case (written, params, outParams, named) =>
      val source = recordingSource()
      val client = JDBCClient(source, Executors.newFixedThreadPool(1))
      try {
        val result = rawCall(client, written, params, outParams)

        result shouldBe a[Failure[_]]
        result.failed.get shouldBe an[IllegalArgumentException]
        result.failed.get.getMessage should include(named)
        source.connectionRequests shouldBe 0
      } finally client.close()
    }
  }

  it should "report the mistake as KO and let the scenario go on" in {
    val source  = recordingSource()
    val stats   = new RecordingStatsEngine
    val tc      = buildTestContextWithClient(JDBCClient(source, Executors.newFixedThreadPool(1)), config, stats)
    val capture = new CaptureAction()
    try {
      DBBaseAction(text("bad call")).rawCall(text("{call f({a}, {b})}")).params("a" -> literal(1)).build(tc.ctx, capture) !
        freshSession()

      capture.awaitCapture() shouldBe true
      capture.capturedSession.isFailed shouldBe true
      capture.invocationCount shouldBe 1
      stats.responses.filter(_.status == KO) should have size 1
      source.connectionRequests shouldBe 0
    } finally tc.close()
  }
}
