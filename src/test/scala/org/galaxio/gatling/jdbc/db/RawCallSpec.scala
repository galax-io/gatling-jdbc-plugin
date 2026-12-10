package org.galaxio.gatling.jdbc.db

import com.zaxxer.hikari.HikariConfig
import io.gatling.commons.stats.KO
import io.gatling.commons.validation.Success
import io.gatling.core.session.Expression
import io.gatling.core.session.el._
import org.galaxio.gatling.jdbc.actions.JdbcActionSpecFixture
import org.galaxio.gatling.jdbc.actions.actions.DBBaseAction
import org.galaxio.gatling.jdbc.db.testsupport.{CallRecordingDataSource, H2, LogCapture}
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

  /** `o` is a VARCHAR and every other OUT parameter an INTEGER, so that registering the types at swapped positions shows. */
  private def sqlTypeOf(outName: String): Int = if (outName == "o") Types.VARCHAR else Types.INTEGER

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
      ("-- leading\n{call f({a})}", "-- leading\n{call f( ?)}", Map("a" -> 1)),
      ("/* first\nsecond */ {call f({a})}", "/* first\nsecond */ {call f( ?)}", Map("a" -> 1)),
      ("{{r}=call f({a})}", "{ ?=call f( ?)}", Map("r" -> 1, "a" -> 2)),
      ("{callId} = CALL f({a})", " ? = CALL f( ?)", Map("callId" -> 1, "a" -> 2)),
      ("{call} = CALL f({a})", " ? = CALL f( ?)", Map("call" -> 1, "a" -> 2)),
      ("{call f('{x}', {a})}", "{call f('{x}',  ?)}", Map("a" -> 1)),
      ("CALL p({a}, {b})", "CALL p( ?,  ?)", Map("a" -> 1, "b" -> 2)),
      ("{res} = CALL f({a})", " ? = CALL f( ?)", Map("res" -> 1, "a" -> 2)),
      // `{call` further into the text opens no escape form: the literal stays a literal
      ("SELECT f('{call ', {a})", "SELECT f('{call ',  ?)", Map("a" -> 1)),
    )

    forms.foreach { case (written, forDriver, positions) =>
      val source = recordingSource()
      val client = JDBCClient(source, Executors.newFixedThreadPool(1))
      try {
        val outNames = positions.keySet.filter(Set("o", "r", "res"))
        val inNames  = positions.keySet.diff(outNames)
        // every value and every SQL type is told apart from the others, so a swap of two positions shows
        val result   = rawCall(
          client,
          written,
          params = inNames.toSeq.map(name => name -> IntParam(positions(name) * 10)),
          outParams = outNames.toSeq.map(name => name -> sqlTypeOf(name)),
        )

        result.isSuccess shouldBe true
        val recorded = source.recordedCalls.loneElement
        recorded.sql shouldBe forDriver
        recorded.executions.get shouldBe 1
        recorded.bound shouldBe inNames.map(name => positions(name) -> positions(name) * 10).toMap
        recorded.registered shouldBe outNames.map(name => positions(name) -> sqlTypeOf(name)).toMap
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
        outParams = Seq("r" -> sqlTypeOf("r"), "o" -> sqlTypeOf("o")),
      )

      result.get shouldBe Map("r" -> 1, "o" -> 3)
      val recorded = source.recordedCalls.loneElement
      recorded.registered shouldBe Map(1 -> Types.INTEGER, 3 -> Types.VARCHAR)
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
      ("{ ?=call f({a}) }", Seq("a" -> IntParam(1)), Seq.empty, "{name}"),
      ("{call f({a}, {b})}", Seq("a" -> IntParam(1)), Seq.empty, "'b'"),
      ("{call f({a})}", Seq.empty, Seq.empty, "'a'"),
      ("{call f({a})}", Seq("a" -> IntParam(1)), Seq("o" -> Types.INTEGER), "not found in SQL placeholders: o"),
      ("CALL p({a}, {b", Seq("a" -> IntParam(1), "b" -> IntParam(2)), Seq.empty, "'b' is not closed"),
      ("{call f({a}, {b)", Seq("a" -> IntParam(1), "b" -> IntParam(2)), Seq.empty, "'b)' is not closed"),
      (
        "{call f({a})}",
        Seq("a" -> IntParam(1), "b" -> IntParam(2)),
        Seq.empty,
        "IN parameter(s) not found in SQL placeholders: b",
      ),
      ("{call f({x})}", Seq("x" -> IntParam(1)), Seq("x" -> Types.INTEGER), "both IN and OUT, which a call does not support: x"),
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

  it should "report each mistake in the text as KO, let the scenario go on and keep the data out of the report" in {
    val LoggerName = "org.galaxio.gatling.jdbc.actions.ActionBase"
    val hint       = "{ {name} = call … }"
    // text, IN, OUT, the part of the DEBUG log that names the parameter, and whether the KO report may carry the message
    val cases      = Seq[(String, Seq[(String, Expression[Any])], Seq[(String, Int)], String, Boolean)](
      ("{? = call f({a})}", Seq("a" -> literal(1)), Seq.empty, hint, true),
      ("{call f({alpha}, {bravo})}", Seq("alpha" -> literal(1)), Seq.empty, "'bravo'", false),
      ("{call f({alpha})}", Seq.empty, Seq.empty, "'alpha'", false),
      ("{call f({alpha})}", Seq("alpha" -> literal(1)), Seq("secret_out" -> Types.INTEGER), "secret_out", false),
    )

    cases.foreach { case (written, in, out, named, reported) =>
      val source  = recordingSource()
      val stats   = new RecordingStatsEngine
      val tc      = buildTestContextWithClient(JDBCClient(source, Executors.newFixedThreadPool(1)), config, stats)
      val capture = new CaptureAction()
      try {
        val logged = LogCapture.capture(LoggerName) {
          DBBaseAction(text("bad call")).rawCall(text(written)).params(in: _*).outParams(out: _*).build(tc.ctx, capture) !
            freshSession()
          capture.awaitCapture() shouldBe true
        }

        withClue(s"$written: ") {
          capture.capturedSession.isFailed shouldBe true
          capture.invocationCount shouldBe 1
          source.connectionRequests shouldBe 0
          val response = stats.responses.loneElement
          response.status shouldBe KO
          val message  = response.message.getOrElse("")
          if (reported) {
            message should include("UnnamedReturnValueException")
            message should include(hint)
          } else {
            message should include("IllegalArgumentException")
            message should not include named.replace("'", "")
            message should not include "not found in SQL placeholders"
          }
          logged.mkString("\n") should include(named)
        }
      } finally tc.close()
    }
  }

  it should "report an expression that cannot be resolved as KO, let the scenario go on and take no connection" in {
    val unresolved = "#{missing}".el[Any]
    val cases      = Seq[(String, Expression[String], Seq[(String, Expression[Any])])](
      ("the text", "#{missing}".el[String], Seq.empty),
      ("an IN value", text("{call f({a})}"), Seq("a" -> unresolved)),
    )

    cases.foreach { case (what, callText, in) =>
      val source  = recordingSource()
      val stats   = new RecordingStatsEngine
      val tc      = buildTestContextWithClient(JDBCClient(source, Executors.newFixedThreadPool(1)), config, stats)
      val capture = new CaptureAction()
      try {
        DBBaseAction(text("unresolved")).rawCall(callText).params(in: _*).build(tc.ctx, capture) ! freshSession()

        withClue(s"$what: ") {
          capture.awaitCapture() shouldBe true
          capture.invocationCount shouldBe 1
          capture.capturedSession.isFailed shouldBe true
          val response = stats.responses.loneElement
          response.status shouldBe KO
          response.requestName shouldBe "unresolved"
          stats.crashes.loneElement.requestName shouldBe "unresolved"
          source.connectionRequests shouldBe 0
        }
      } finally tc.close()
    }
  }
}
