package org.galaxio.gatling.javaapi

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

/** The `org.galaxio.gatling.javaapi` facade is replaced in 2.0.0: every public type of it says so to javac. */
class FacadeDeprecationSpec extends AnyFlatSpec with Matchers {

  private val facade = Seq(
    "org.galaxio.gatling.javaapi.JdbcDsl",
    "org.galaxio.gatling.javaapi.actions.BatchAction",
    "org.galaxio.gatling.javaapi.actions.BatchActionBuilder",
    "org.galaxio.gatling.javaapi.actions.BatchInsertAction",
    "org.galaxio.gatling.javaapi.actions.BatchInsertBaseAction",
    "org.galaxio.gatling.javaapi.actions.BatchParameterizedUpdateAction",
    "org.galaxio.gatling.javaapi.actions.BatchUpdateAction",
    "org.galaxio.gatling.javaapi.actions.BatchUpdateBaseAction",
    "org.galaxio.gatling.javaapi.actions.BatchUpdateValuesStepAction",
    "org.galaxio.gatling.javaapi.actions.DBBaseAction",
    "org.galaxio.gatling.javaapi.actions.DBCallActionBuilder",
    "org.galaxio.gatling.javaapi.actions.DBCallActionParamStep",
    "org.galaxio.gatling.javaapi.actions.DBInsertActionBuilder",
    "org.galaxio.gatling.javaapi.actions.DBInsertActionValuesStep",
    "org.galaxio.gatling.javaapi.actions.QueryActionBuilder",
    "org.galaxio.gatling.javaapi.actions.QueryActionParamsStep",
    "org.galaxio.gatling.javaapi.actions.RawCallActionBuilder",
    "org.galaxio.gatling.javaapi.actions.RawSqlActionBuilder",
    "org.galaxio.gatling.javaapi.check.simpleCheckType",
    "org.galaxio.gatling.javaapi.internal.Utils",
    "org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilder",
    "org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilderBase",
    "org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilderConnectionSettingsStep",
    "org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilderPasswordStep",
    "org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilderUsernameStep",
  )

  "Every type of the 1.x Java facade" should "be deprecated for removal since 1.9.0" in {
    val unmarked = facade.filterNot { name =>
      Option(Class.forName(name).getAnnotation(classOf[java.lang.Deprecated]))
        .exists(a => a.forRemoval() && a.since() == "1.9.0")
    }

    unmarked shouldBe empty
  }
}
