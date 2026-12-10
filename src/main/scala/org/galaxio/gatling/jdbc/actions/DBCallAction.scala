package org.galaxio.gatling.jdbc.actions

import io.gatling.commons.validation
import io.gatling.commons.validation.SuccessWrapper
import io.gatling.core.action.{Action, ChainableAction}
import io.gatling.core.session.{Expression, Session}
import io.gatling.core.stats.StatsEngine
import io.gatling.core.structure.ScenarioContext
import io.gatling.core.util.NameGen
import org.galaxio.gatling.jdbc.db.SQL

case class DBCallAction(
    requestName: Expression[String],
    procedureName: Expression[String],
    next: Action,
    ctx: ScenarioContext,
    sessionParams: Seq[(String, Expression[Any])],
    outParams: Seq[(String, Int)],
) extends ChainableAction with NameGen with ActionBase {

  override val name: String = genName("jdbcCallAction")

  private def makeCallString(procedureName: String, inParams: Seq[(String, Any)], outParams: Seq[(String, Int)]) = {
    val in  = inParams.map(s => s"{${s._1}}").mkString(",")
    val out = outParams.map(s => s"${s._1} =>{${s._1}}").mkString(",")
    s"CALL $procedureName (${Seq(in, out).filter(_.nonEmpty).mkString(", ")})"
  }

  override def execute(session: Session): Unit =
    (for {
      rn       <- requestName(session)
      // #90: the resolved name is feeder-reachable input — validate against the identifier grammar before any CALL text exists
      pName    <- procedureName(session).flatMap(validIdentifier)
      pParams  <- sessionParams
                    .foldLeft(Seq.empty[(String, Any)].success) { case (r, (k, v)) =>
                      r.flatMap(seq => v(session).map(rv => seq :+ (k -> rv)))
                    }
      sql       = SQL(makeCallString(pName, pParams, outParams))
                    .withParamsMap(pParams.toMap)
                    .withOutParams(outParams)
      startTime = now
    } yield dbClient.call(sql.sql, sql.params, sql.outParams)(reportCallResult(session, startTime, rn)))
      .onFailure(crashOnFailure(session, requestName))

  override def statsEngine: StatsEngine = ctx.coreComponents.statsEngine
}
