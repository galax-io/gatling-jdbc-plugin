package org.galaxio.gatling.jdbc.actions

import io.gatling.core.action.{Action, ChainableAction}
import io.gatling.core.session.{Expression, Session}
import io.gatling.core.stats.StatsEngine
import io.gatling.core.structure.ScenarioContext
import io.gatling.core.util.NameGen
import org.galaxio.gatling.jdbc.db.SQL

case class DBRawCallAction(
    requestName: Expression[String],
    text: Expression[String],
    next: Action,
    ctx: ScenarioContext,
    sessionParams: Seq[(String, Expression[Any])],
    outParams: Seq[(String, Int)],
) extends ChainableAction with NameGen with ActionBase {

  override val name: String = genName("jdbcRawCallAction")

  override def execute(session: Session): Unit =
    (for {
      rn           <- requestName(session)
      resolvedText <- text(session)
      pParams      <- resolveParams(session, sessionParams)
      sql           = SQL(resolvedText).withParamsMap(pParams).withOutParams(outParams)
      startTime     = now
    } yield dbClient.rawCall(sql.sql, sql.params, sql.outParams)(reportCallResult(session, startTime, rn)))
      .onFailure(crashOnFailure(session, requestName))

  override def statsEngine: StatsEngine = ctx.coreComponents.statsEngine
}
