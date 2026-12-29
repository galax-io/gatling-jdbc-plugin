package org.galaxio.gatling.jdbc.actions

import io.gatling.commons.stats.OK
import io.gatling.commons.validation.{SuccessWrapper, Validation}
import io.gatling.core.action.{Action, ChainableAction}
import io.gatling.core.session.{Expression, Session}
import io.gatling.core.stats.StatsEngine
import io.gatling.core.structure.ScenarioContext
import io.gatling.core.util.NameGen
import org.galaxio.gatling.jdbc.db._

import scala.util.{Failure, Success}

import actions.{BatchAction, BatchInsertAction, BatchParameterizedUpdateAction, BatchUpdateAction}

final case class DBBatchAction(
    batchName: Expression[String],
    actions: Seq[BatchAction],
    next: Action,
    ctx: ScenarioContext,
) extends ChainableAction with NameGen with ActionBase {

  private implicit class TrSeq[+T](seq: Seq[T]) {
    def traverse[S](f: T => Validation[S]): Validation[Seq[S]] =
      seq.foldRight(Seq.empty[S].success)((i, r) => r.flatMap(s => f(i).map(s.prepended)))
  }

  override val name: String = genName("jdbcBatchAction")

  private def resolveBatchAction(session: Session): PartialFunction[BatchAction, Validation[SqlWithParam]] = {

    case BatchUpdateAction(tableName, updateValues, None) =>
      for {
        tName   <- tableName(session).flatMap(validIdentifier)
        _       <- validIdentifiers(updateValues.map(_._1))
        iParams <- resolveParams(session, updateValues)
        sql     <- SQL(s"UPDATE $tName SET ${iParams.map(c => s"${c._1} = {${c._1}}").mkString(",")}")
                     .withParamsMap(iParams)
                     .success
      } yield sql

    case BatchUpdateAction(tableName, updateValues, Some(whereExpression)) =>
      // the WHERE fragment is user-authored SQL by contract and is deliberately not validated
      for {
        tName         <- tableName(session).flatMap(validIdentifier)
        _             <- validIdentifiers(updateValues.map(_._1))
        iParams       <- resolveParams(session, updateValues)
        resolvedWhere <- whereExpression(session)
        sql           <- SQL(s"UPDATE $tName SET ${iParams.map(c => s"${c._1} = {${c._1}}").mkString(",")} WHERE $resolvedWhere")
                           .withParamsMap(iParams)
                           .success
      } yield sql

    case BatchParameterizedUpdateAction(tableName, updateValues, whereClause, whereParams) =>
      // #125: the clause is author-fixed at construction (EL rejected there); dynamic values arrive only through whereParams
      // and are bound as prepared-statement data — they can match rows, never reshape the predicate
      for {
        tName   <- tableName(session).flatMap(validIdentifier)
        _       <- validIdentifiers(updateValues.map(_._1))
        iParams <- resolveParams(session, updateValues)
        wParams <- resolveParams(session, whereParams)
        sql     <- SQL(s"UPDATE $tName SET ${iParams.map(c => s"${c._1} = {${c._1}}").mkString(",")} WHERE $whereClause")
                     .withParamsMap(iParams ++ wParams)
                     .success
      } yield sql

    case BatchInsertAction(tableName, columns, sessionValues) =>
      for {
        tName   <- tableName(session).flatMap(validIdentifier)
        _       <- validIdentifiers(columns.names)
        iParams <- resolveParams(session, sessionValues)
        sql     <-
          SQL(s"INSERT INTO $tName (${columns.names.mkString(",")}) VALUES(${columns.names.map(s => s"{$s}").mkString(",")})")
            .withParamsMap(iParams)
            .success
      } yield sql
  }

  override protected def execute(session: Session): Unit =
    (for {
      resolvedBatchName    <- batchName(session)
      sqlQueriesWithParams <- actions.traverse(resolveBatchAction(session))
      startTime             = now
    } yield dbClient.batch(sqlQueriesWithParams) {
      case Success(_)         => executeNext(session, startTime, now, OK, next, resolvedBatchName, None, None)
      case Failure(exception) => reportError(session, startTime, resolvedBatchName, exception)
    })
      .onFailure(crashOnFailure(session, batchName))

  override def statsEngine: StatsEngine = ctx.coreComponents.statsEngine
}
