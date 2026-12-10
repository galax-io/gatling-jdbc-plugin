package org.galaxio.gatling.jdbc.javaapi

import io.gatling.commons.validation.Success
import org.galaxio.gatling.jdbc.actions.SessionFixture
import org.galaxio.gatling.javaapi.actions.{DBBaseAction, DBCallActionBuilder}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

import java.sql.Types
import java.util
import scala.annotation.nowarn

/** The Java facade of `call`: the order of the arguments (BCKLG-535). */
class CallFacadeSpec extends AnyFlatSpec with Matchers with SessionFixture {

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

  "rawCall" should "carry the text, the IN values and the OUT parameters to the Scala builder" in {
    val builder = new DBBaseAction(org.galaxio.gatling.jdbc.actions.actions.DBBaseAction(_ => Success("raw-facade")))
      .rawCall("{call f({a}, {o})}")
      .params(util.Map.of[String, Object]("a", Int.box(5)))
      .outParams(util.Map.of[String, Integer]("o", Types.INTEGER))

    val scala = builder.asScala().asInstanceOf[org.galaxio.gatling.jdbc.actions.actions.RawCallActionBuilder]
    scala.text(freshSession()).toOption.get shouldBe "{call f({a}, {o})}"
    scala.sessionParams.map(_._1) shouldBe Seq("a")
    scala.outParams shouldBe Seq("o" -> Types.INTEGER)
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
