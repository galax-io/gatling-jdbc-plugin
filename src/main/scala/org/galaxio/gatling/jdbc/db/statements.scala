package org.galaxio.gatling.jdbc.db

import org.galaxio.gatling.jdbc.db.JDBCClient.Interpolator.InterpolatorCtx

import java.sql.{CallableStatement, PreparedStatement, ResultSet, Statement, Timestamp}
import scala.concurrent.{ExecutionContext, Future}

object statements {

  /** The failure of a SQL placeholder with no parameter binding, the same for prepared and callable statements. */
  private def unboundPlaceholder(name: String): IllegalArgumentException =
    new IllegalArgumentException(s"SQL placeholder '$name' has no corresponding parameter binding")

  /** The one place that picks the JDBC setter of a parameter, shared by prepared and callable statements. */
  private def bind(stmt: PreparedStatement, index: Int, value: ParamVal): Unit = value match {
    case IntParam(v)        => stmt.setInt(index, v)
    case DoubleParam(v)     => stmt.setDouble(index, v)
    case StrParam(v)        => stmt.setString(index, v)
    case LongParam(v)       => stmt.setLong(index, v)
    case NullParam          => stmt.setObject(index, null)
    case DateParam(v)       => stmt.setTimestamp(index, Timestamp.valueOf(v))
    case BooleanParam(v)    => stmt.setBoolean(index, v)
    case UUIDParam(v)       => stmt.setObject(index, v)
    case BigDecimalParam(v) => stmt.setBigDecimal(index, v)
    case TimestampParam(v)  => stmt.setTimestamp(index, v)
    case SqlDateParam(v)    => stmt.setDate(index, v)
    case SqlTimeParam(v)    => stmt.setTime(index, v)
  }

  private def bindAll(stmt: PreparedStatement, name: String, indexes: List[Int], params: Map[String, ParamVal]): Unit =
    params.get(name) match {
      case Some(value) => indexes.foreach(bind(stmt, _, value))
      case None        => throw unboundPlaceholder(name)
    }

  implicit class PreparedStatementOps(private val stmt: PreparedStatement) {
    def setParams(interpolated: InterpolatorCtx, params: Map[String, ParamVal]): Unit = {
      if (params.nonEmpty) {
        interpolated.m.foreach { case (name, indexes) => bindAll(stmt, name, indexes, params) }
      }
    }
  }

  implicit class CallableStatementOps(private val stmt: CallableStatement) {
    def setParams(
        interpolated: InterpolatorCtx,
        inParams: Map[String, ParamVal],
        outParams: Map[String, Int],
    ): Unit = {
      if (inParams.nonEmpty || outParams.nonEmpty)
        interpolated.m.foreach {
          case (name, indexes) if outParams.contains(name) =>
            indexes.foreach(stmt.registerOutParameter(_, outParams(name)))
          case (name, indexes)                             => bindAll(stmt, name, indexes, inParams)
        }
    }

    /** Read all registered OUT parameters after execution.
      *
      * @param outParams
      *   map of parameter name to its 1-based JDBC index (as built by the interpolator)
      * @return
      *   a map of parameter name to the value returned by the database
      */
    def getOutParams(outParams: Map[String, List[Int]]): Map[String, Any] =
      outParams.map { case (name, indexes) =>
        // Use the first index for each named parameter (names are unique in stored proc signatures)
        name -> stmt.getObject(indexes.head)
      }
  }
}
