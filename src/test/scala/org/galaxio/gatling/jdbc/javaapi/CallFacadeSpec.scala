package org.galaxio.gatling.jdbc.javaapi

import io.gatling.commons.validation.Success
import org.galaxio.gatling.jdbc.actions.JdbcActionSpecFixture
import org.galaxio.gatling.javaapi.actions.{DBBaseAction, DBCallActionBuilder, RawCallActionBuilder}
import org.scalatest.LoneElement
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

import java.sql.Types
import java.util
import scala.annotation.nowarn

/** The Java facade of `call`: the order of the arguments (BCKLG-535). */
class CallFacadeSpec extends AnyFlatSpec with Matchers with LoneElement with JdbcActionSpecFixture {

  private def call(name: String) =
    new DBBaseAction(org.galaxio.gatling.jdbc.actions.actions.DBBaseAction(_ => Success("call-facade"))).call(name)

  private def scalaOf(builder: DBCallActionBuilder): org.galaxio.gatling.jdbc.actions.actions.DBCallActionBuilder =
    builder.asScala().asInstanceOf[org.galaxio.gatling.jdbc.actions.actions.DBCallActionBuilder]

  private def valueOf(expression: io.gatling.core.session.Expression[Any], session: io.gatling.core.session.Session): Any =
    expression(session).toOption.get

  "the chain of call" should "keep the order of the calls inside the IN and inside the OUT parameters" in {
    val session = freshSession(attributes = Map("v" -> "from-session"))

    val builder = call("P")
      .param("p3", 3)
      .param("p1", "#{v}")
      .param("p2", 2L)
      .outParam("o2", Types.INTEGER)
      .outParam("o1", Types.VARCHAR)

    val in = scalaOf(builder).sessionParams
    in.map(_._1) shouldBe Seq("p3", "p1", "p2")
    valueOf(in(0)._2, session) shouldBe 3
    valueOf(in(1)._2, session) shouldBe "from-session"
    valueOf(in(2)._2, session) shouldBe 2L
    scalaOf(builder).outParams shouldBe Seq("o2" -> Types.INTEGER, "o1" -> Types.VARCHAR)
  }

  it should "start with an OUT parameter and leave the IN parameters empty" in {
    val builder = call("p").outParam("answer", Types.INTEGER)

    scalaOf(builder).sessionParams shouldBe empty
    scalaOf(builder).outParams shouldBe Seq("answer" -> Types.INTEGER)
  }

  it should "leave the builder it was called on unchanged" in {
    val first  = call("P").param("a", 1)
    val second = first.param("b", 2).outParam("o", Types.INTEGER)

    scalaOf(first).sessionParams.map(_._1) shouldBe Seq("a")
    scalaOf(first).outParams shouldBe empty
    scalaOf(second).sessionParams.map(_._1) shouldBe Seq("a", "b")
  }

  it should "add after the Map overloads, which it does not replace" in {
    val in = new util.LinkedHashMap[String, Object]()
    in.put("a", Int.box(1))

    @nowarn("cat=deprecation")
    val builder = call("P").params(in).param("b", 2)

    scalaOf(builder).sessionParams.map(_._1) shouldBe Seq("a", "b")
  }

  private def rawCall(text: String) =
    new DBBaseAction(org.galaxio.gatling.jdbc.actions.actions.DBBaseAction(_ => Success("raw-facade"))).rawCall(text)

  private def rawScalaOf(builder: RawCallActionBuilder): org.galaxio.gatling.jdbc.actions.actions.RawCallActionBuilder =
    builder.asScala().asInstanceOf[org.galaxio.gatling.jdbc.actions.actions.RawCallActionBuilder]

  "rawCall" should "carry the text, the IN values and the OUT parameters to the Scala builder" in {
    val session = freshSession(attributes = Map("v" -> "from-session"))
    val in      = new util.LinkedHashMap[String, Object]()
    in.put("typed", Int.box(5))
    in.put("expression", "#{v}")
    in.put("plain", "text")

    val scala = rawScalaOf(
      rawCall("{call f({typed}, {expression}, {plain}, {o})}")
        .params(in)
        .outParams(util.Map.of[String, Integer]("o", Types.INTEGER)),
    )

    scala.text(session).toOption.get shouldBe "{call f({typed}, {expression}, {plain}, {o})}"
    scala.sessionParams.map { case (name, expression) => name -> valueOf(expression, session) }.toMap shouldBe
      Map("typed" -> 5, "expression" -> "from-session", "plain" -> "text")
    scala.outParams shouldBe Seq("o" -> Types.INTEGER)
  }

  it should "read the Gatling EL of the text from the session" in {
    val session = freshSession(attributes = Map("function" -> "ABS"))

    val scala = rawScalaOf(rawCall("{call #{function}({a})}"))

    scala.text(session).toOption.get shouldBe "{call ABS({a})}"
  }

  it should "replace the IN values and the OUT parameters on a repeated call" in {
    val session = freshSession()
    val builder = rawCall("{call f({a}, {b}, {o}, {p})}")
      .params(util.Map.of[String, Object]("a", Int.box(1)))
      .params(util.Map.of[String, Object]("b", Int.box(2)))
      .outParams(util.Map.of[String, Integer]("o", Types.INTEGER))
      .outParams(util.Map.of[String, Integer]("p", Types.VARCHAR))

    val scala = rawScalaOf(builder)
    scala.sessionParams.map(p => p._1 -> valueOf(p._2, session)) shouldBe Seq("b" -> 2)
    scala.outParams shouldBe Seq("p" -> Types.VARCHAR)
  }

  it should "run a call written as `{ {r} = call ABS({a}) }` on H2 and store the return value in the session" in {
    val tc      = buildRealTestContext("java_raw_call", 2, config)
    val capture = new CaptureAction()
    try {
      rawCall("{ {r} = call ABS({a}) }")
        .params(util.Map.of[String, Object]("a", "#{v}"))
        .outParams(util.Map.of[String, Integer]("r", Types.INTEGER))
        .asScala()
        .build(tc.ctx, capture) ! freshSession(attributes = Map("v" -> -7))

      capture.awaitCapture() shouldBe true
      capture.capturedSession.isFailed shouldBe false
      capture.capturedSession.attributes("r") shouldBe 7
    } finally tc.close()
  }

  "the Scala builder of rawCall" should "replace the IN values and the OUT parameters on a repeated call" in {
    val session = freshSession()
    val builder = org.galaxio.gatling.jdbc.actions.actions
      .RawCallActionBuilder(_ => Success("n"), _ => Success("{call f({a}, {b}, {o}, {p})}"))
      .params("a" -> (_ => Success(1)))
      .params("b" -> (_ => Success(2)))
      .outParams("o" -> Types.INTEGER)
      .outParams("p" -> Types.VARCHAR)

    builder.sessionParams.map(p => p._1 -> valueOf(p._2, session)) shouldBe Seq("b" -> 2)
    builder.outParams shouldBe Seq("p" -> Types.VARCHAR)
  }

  "the Map overload outParams of call" should "replace the OUT parameters added by outParam" in {
    @nowarn("cat=deprecation")
    val builder = call("P").outParam("a", Types.INTEGER).outParams(util.Map.of[String, Integer]("b", Types.VARCHAR))

    scalaOf(builder).outParams shouldBe Seq("b" -> Types.VARCHAR)
  }

  "the chain of call" should "keep the IN parameters before the OUT ones however the calls are mixed" in {
    val session = freshSession()
    val builder = call("P").outParam("o", Types.INTEGER).param("a", 5).outParam("p", Types.VARCHAR).param("b", 6)

    scalaOf(builder).sessionParams.map(p => p._1 -> valueOf(p._2, session)) shouldBe Seq("a" -> 5, "b" -> 6)
    scalaOf(builder).outParams shouldBe Seq("o" -> Types.INTEGER, "p" -> Types.VARCHAR)
  }

  it should "keep a null value as null" in {
    val builder = call("P").param("n", null)

    Option(valueOf(scalaOf(builder).sessionParams.loneElement._2, freshSession())) shouldBe None
  }

  "the Map overloads of call" should "keep the insertion order of a LinkedHashMap" in {
    val in  = new util.LinkedHashMap[String, Object]()
    in.put("p3", Int.box(3))
    in.put("p1", "one")
    in.put("p2", Long.box(2L))
    val out = new util.LinkedHashMap[String, Integer]()
    out.put("o2", Types.INTEGER)
    out.put("o1", Types.VARCHAR)

    @nowarn("cat=deprecation")
    val builder = call("P").params(in).outParams(out)

    scalaOf(builder).sessionParams.map(_._1) shouldBe Seq("p3", "p1", "p2")
    scalaOf(builder).outParams shouldBe Seq("o2" -> Types.INTEGER, "o1" -> Types.VARCHAR)
  }
}
