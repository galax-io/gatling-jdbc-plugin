package org.galaxio.gatling.jdbc.db

import com.zaxxer.hikari.HikariDataSource

import java.sql.{CallableStatement, Connection, PreparedStatement, ResultSet, Statement}
import java.util.concurrent.{ExecutorService, TimeUnit}
import java.util.regex.Pattern
import scala.concurrent.duration.{Duration, FiniteDuration}
import scala.concurrent.{ExecutionContext, Future}
import scala.util.control.NonFatal
import scala.util.{Try, Using}

import JDBCClient.Interpolator
import JDBCClient.Interpolator.InterpolatorCtx
import JDBCClient.RawCallText
import statements._

object JDBCClient {
  object Interpolator {
    type ParamToIndexesMap = Map[String, List[Int]]
    case class InterpolatorCtx(
        queryString: String,
        paramName: String,
        paramIndex: Int,
        inCurlyBraces: Boolean,
        m: ParamToIndexesMap,
    )
    private[this] def putToCtx(ctx: Map[String, List[Int]], name: String, number: Int): Map[String, List[Int]] = {
      val numbers = ctx.getOrElse(name, List.empty[Int])
      ctx ++ Map((name, number :: numbers))
    }

    /** One pass over `sql`: string literals `'…'`, quoted identifiers `"…"`, `--` comments up to the end of the line and block
      * comments up to their first closing marker are copied as written, so a brace inside them is never a placeholder.
      */
    def interpolate(sql: String): InterpolatorCtx = {
      val query         = new java.lang.StringBuilder(sql.length)
      val name          = new java.lang.StringBuilder
      var n             = 0                            // scalafix:ok DisableSyntax.var
      var m             = Map.empty[String, List[Int]] // scalafix:ok DisableSyntax.var
      var inCurlyBraces = false                        // scalafix:ok DisableSyntax.var

      def closedBy(marker: String, from: Int): Int = sql.indexOf(marker, from) match {
        case -1  => sql.length
        case end => end + marker.length
      }

      def lineEnd(from: Int): Int = sql.indexWhere(c => c == '\n' || c == '\r', from) match {
        case -1  => sql.length
        case end => end
      }

      var i = 0 // scalafix:ok DisableSyntax.var
      while (i < sql.length) { // scalafix:ok DisableSyntax.while
        val c = sql.charAt(i)
        if (inCurlyBraces) {
          if (c == '}') {
            n += 1
            m = putToCtx(m, name.toString, n)
            query.append(" ?")
            name.setLength(0)
            inCurlyBraces = false
          } else name.append(c)
          i += 1
        } else if (c == '{') {
          inCurlyBraces = true
          i += 1
        } else {
          val end = c match {
            case '\'' | '"'                     => closedBy(c.toString, i + 1)
            case '-' if sql.startsWith("--", i) => lineEnd(i + 2)
            case '/' if sql.startsWith("/*", i) => closedBy("*/", i + 2)
            case _                              => i + 1
          }
          query.append(sql, i, end)
          i = end
        }
      }
      InterpolatorCtx(query.toString, name.toString, n, inCurlyBraces, m)
    }
  }

  /** Reads the text of a `rawCall`: the JDBC escape forms `{call …}` and `{ {name} = call … }` keep their outer brace, the rest
    * is read by [[Interpolator.interpolate]] as written.
    */
  private[db] object RawCallText {

    /** The start of an escape form: after blanks and comments, an opening brace that is followed by `call`, or by a
      * placeholder, `=` and `call`. Group 1 is a bare `?` in place of the placeholder.
      */
    private val EscapeForm = Pattern.compile(
      """(?:\s++|--[^\r\n]*+|/\*.*?\*/)*+\{(?=\s*(?:(?:(\?)|\{[^}]*\})\s*=\s*)?call\s)""",
      Pattern.CASE_INSENSITIVE | Pattern.DOTALL,
    )

    /** A placeholder left open at the end of the text is refused: the reader would drop the rest of the text. */
    def parse(text: String): InterpolatorCtx = {
      val form   = EscapeForm.matcher(text)
      val parsed =
        if (form.lookingAt()) {
          if (Option(form.group(1)).isDefined) throw new UnnamedReturnValueException
          val rest = Interpolator.interpolate(text.substring(form.end))
          rest.copy(queryString = text.substring(0, form.end) + rest.queryString)
        } else Interpolator.interpolate(text)
      if (parsed.inCurlyBraces)
        throw new IllegalArgumentException(s"SQL placeholder '${parsed.paramName}' is not closed by '}'")
      parsed
    }

    /** Every placeholder is bound, every IN and OUT parameter is in the text, and no name is both IN and OUT, otherwise the
      * call is refused before it takes a connection.
      */
    def requireNamesMatch(parsed: InterpolatorCtx, inParams: Seq[String], outParams: Seq[String]): Unit = {
      def refuse(what: String, names: Seq[String]): Unit =
        if (names.nonEmpty) throw new IllegalArgumentException(s"$what: ${names.distinct.mkString(", ")}")

      parsed.m.keys.toSeq.sorted.find(name => !inParams.contains(name) && !outParams.contains(name)).foreach { name =>
        throw new IllegalArgumentException(s"SQL placeholder '$name' has no corresponding parameter binding")
      }
      refuse("Parameter(s) declared both IN and OUT, which a call does not support", inParams.filter(outParams.contains))
      refuse("IN parameter(s) not found in SQL placeholders", inParams.filterNot(parsed.m.contains))
      refuse("OUT parameter(s) not found in SQL placeholders", outParams.filterNot(parsed.m.contains))
    }
  }

  /** Auto-commit is a hard requirement (#88): Hikari rolls back dirty connections on checkin and connections are never pinned
    * to a virtual user, so a cross-action transaction can never commit — autoCommit=false only produces OK reports for writes
    * that silently vanish.
    */
  private[jdbc] val AutoCommitRequiredMessage: String =
    "gatling-jdbc requires auto-commit connections: the pool rolls back dirty connections after every action and " +
      "connections are not pinned to virtual users, so cross-action transactions can never commit. " +
      "Remove setAutoCommit(false) from the HikariConfig; for transactional work use the batch DSL " +
      "(one plugin-managed transaction per request) or a single rawSql action containing the whole BEGIN; ...; COMMIT block."

  def apply(pool: HikariDataSource, blockingPool: ExecutorService, queryTimeout: Option[FiniteDuration] = None): JDBCClient =
    new JDBCClient(pool, blockingPool, queryTimeout)
}

class JDBCClient(pool: HikariDataSource, val blockingPool: ExecutorService, queryTimeout: Option[FiniteDuration] = None) {
  // Enforced in the primary constructor, not just the companion `apply` (#88): a public class with no guard here would let
  // `new JDBCClient(...)` bypass the check entirely and reproduce the silent OK-without-persistence defect.
  if (!pool.isAutoCommit) throw new IllegalArgumentException(JDBCClient.AutoCommitRequiredMessage)

  private implicit val ec: ExecutionContext = ExecutionContext.fromExecutorService(blockingPool)

  private val queryTimeoutSeconds: Option[Int] = queryTimeout.map { d =>
    val secs = d.toSeconds
    if (secs == 0 && d > Duration.Zero) 1 // round up sub-second to 1s minimum
    else math.max(0, secs.toInt)
  }

  /** Streaming hint for the discard path — the drain holds at most one fetch batch in driver memory. */
  private val DiscardFetchSize = 1000

  /** Plugin-managed transaction: auto-commit disabled for the scope, restored on release. The primary failure must be THROWN
    * out of `op` (never returned as a value) so `Using.Manager` suppresses release failures onto it instead of replacing it
    * (#84).
    */
  private def withTransaction[T](op: (Connection, TransactionScope) => T): Try[T] =
    Using.Manager { use =>
      val conn  = use(pool.getConnection)
      val scope = use(new TransactionScope(conn))
      op(conn, scope)
    }

  private def withStatement[T](op: (Using.Manager, Statement) => T): Try[T] =
    Using.Manager { use =>
      val conn = use(pool.getConnection)
      val stmt = use(conn.createStatement)
      queryTimeoutSeconds.foreach(stmt.setQueryTimeout)
      op(use, stmt)
    }

  private def withPreparedStatement[T](sql: String, params: Map[String, ParamVal])(
      op: (Using.Manager, PreparedStatement) => T,
  ): Try[T] =
    Using.Manager { use =>
      val conn            = use(pool.getConnection)
      val interpolatedCtx = Interpolator.interpolate(sql)
      val stmt            = use(conn.prepareStatement(interpolatedCtx.queryString))
      queryTimeoutSeconds.foreach(stmt.setQueryTimeout)
      stmt.setParams(interpolatedCtx, params)
      op(use, stmt)
    }

  private def withCallableStatement[T](
      interpolate: => InterpolatorCtx,
      inParams: Map[String, ParamVal],
      outParams: Map[String, Int],
  )(op: (Using.Manager, CallableStatement) => T): Try[T] = {
    Using.Manager { use =>
      val conn            = use(pool.getConnection())
      val interpolatedCtx = interpolate
      val stmt            = use(conn.prepareCall(interpolatedCtx.queryString))
      queryTimeoutSeconds.foreach(stmt.setQueryTimeout)
      stmt.setParams(interpolatedCtx, inParams, outParams)
      op(use, stmt)
    }
  }

  def executeRaw[U](sql: String)(consumer: Try[Boolean] => U): Future[U] = Future {
    val result = withStatement { (_, stmt) =>
      stmt.execute(sql)
    }
    consumer(result)
  }

  def executeSelect[U](
      sql: String,
      params: Seq[(String, ParamVal)],
  )(consumer: Try[List[Map[String, Any]]] => U): Future[U] =
    executeSelect(sql, params, None)(consumer)

  /** Materializing select with an optional row cap (#86). Exceeding the cap fails the operation — truncated check input would
    * be silent wrong data.
    *
    * The cap is enforced by reading at most `cap` rows, then peeking one more `ResultSet.next()` call WITHOUT mapping or
    * detaching it: an overflow row is rejected without its (possibly large BLOB/CLOB) content ever being copied into memory —
    * doing that first would defeat the cap's own point.
    */
  def executeSelect[U](
      sql: String,
      params: Seq[(String, ParamVal)],
      maxRows: Option[Int],
  )(consumer: Try[List[Map[String, Any]]] => U): Future[U] = Future {
    val result = withPreparedStatement(sql, params.toMap) { (use, stmt) =>
      maxRows.foreach(applyDriverRowGuard(stmt, _))
      val rs     = use(stmt.executeQuery)
      val labels = validatedResultLabels(rs)
      val rows   = List.newBuilder[Map[String, Any]]
      maxRows match {
        case Some(cap) =>
          var read = 0 // scalafix:ok DisableSyntax.var
          while (read < cap && rs.next()) { // scalafix:ok DisableSyntax.while
            rows += record(rs, labels)
            read += 1
          }
          if (rs.next()) throw maxRowsExceeded(cap)
        case None      =>
          while (rs.next()) rows += record(rs, labels) // scalafix:ok DisableSyntax.while
      }
      rows.result()
    }
    consumer(result)
  }

  /** Drains the full ResultSet without retaining rows and returns the row count (#86): the path for queries with no checks.
    *
    * The drain runs in a plugin-managed read transaction (auto-commit off for the scope) with a forward-only statement and a
    * fetch-size hint — PostgreSQL only streams under exactly these conditions; H2 is indifferent. Duplicate labels are still
    * rejected (#123) and the `maxRows` cap is still enforced: a cap is never silently ignored.
    */
  def executeSelectDiscard[U](
      sql: String,
      params: Seq[(String, ParamVal)],
      maxRows: Option[Int],
  )(consumer: Try[Long] => U): Future[U] = Future {
    val result = withTransaction { (conn, scope) =>
      try {
        val interpolatedCtx = Interpolator.interpolate(sql)
        val count           = Using.resource(
          conn.prepareStatement(interpolatedCtx.queryString, ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY),
        ) { stmt =>
          queryTimeoutSeconds.foreach(stmt.setQueryTimeout)
          stmt.setFetchSize(DiscardFetchSize)
          maxRows.foreach(applyDriverRowGuard(stmt, _))
          stmt.setParams(interpolatedCtx, params.toMap)
          Using.resource(stmt.executeQuery) { rs =>
            validatedResultLabels(rs)
            var count = 0L // scalafix:ok DisableSyntax.var
            while (rs.next()) { // scalafix:ok DisableSyntax.while
              count += 1
              maxRows.foreach(cap => if (count > cap) throw maxRowsExceeded(cap))
            }
            count
          }
        }
        conn.commit()
        count
      } catch {
        case NonFatal(primary) =>
          scope.rollbackAfter(primary)
          throw primary
      }
    }
    consumer(result)
  }

  private def maxRowsExceeded(cap: Int): IllegalStateException = new MaxRowsExceededException(cap)

  /** Best-effort driver-side transfer guard; correctness always comes from counting while reading. Skipped at Int.MaxValue —
    * `cap + 1` would overflow, and a list cannot hold more rows anyway. `setLargeMaxRows` is deliberately NOT used: drivers
    * without it (pgjdbc) raise SQLFeatureNotSupportedException with SQLSTATE 0A000, which HikariCP treats as a connection error
    * state and poisons the pooled connection.
    */
  private def applyDriverRowGuard(stmt: Statement, cap: Int): Unit =
    if (cap < Int.MaxValue) stmt.setMaxRows(cap + 1)

  def executeUpdate[U](sql: String, params: Seq[(String, ParamVal)])(
      consumer: Try[Int] => U,
  ): Future[U] = Future {
    val result = withPreparedStatement(sql, params.toMap) { (_, stmt) =>
      stmt.executeUpdate
    }
    consumer(result)
  }

  /** Execute a stored-procedure call and return the OUT parameter values surfaced by the database.
    *
    * If no OUT parameters are declared, the result will be an empty map. The update-count returned by `executeUpdate` is
    * intentionally not surfaced because stored procedures do not reliably report it across drivers; callers that need row
    * counts should use [[executeUpdate]] instead.
    *
    * @param sqlCall
    *   the CALL statement string (with named placeholders, e.g. `CALL my_proc({in1}, {out1})`)
    * @param params
    *   IN parameter bindings
    * @param outParams
    *   OUT parameter declarations: name → java.sql.Types constant
    * @param consumer
    *   a callback that will be called synchronously on the same thread the SQL call ran on to receive the result
    */
  def call[U](sqlCall: String, params: Seq[(String, ParamVal)], outParams: Seq[(String, Int)])(
      consumer: Try[Map[String, Any]] => U,
  ): Future[U] = Future {
    val result = withCallableStatement(Interpolator.interpolate(sqlCall), params.toMap, outParams.toMap) { (_, stmt) =>
      stmt.executeUpdate()
      if (outParams.isEmpty) {
        Map.empty[String, Any]
      } else {
        val interpolated     = Interpolator.interpolate(sqlCall)
        // Collect only OUT-parameter name → index mappings from the interpolated index map
        val outParamIndexes  = interpolated.m.filter { case (name, _) => outParams.exists(_._1 == name) }
        val missingOutParams = outParams.map(_._1).filterNot(outParamIndexes.contains)
        if (missingOutParams.nonEmpty) {
          throw new IllegalArgumentException(
            s"OUT parameter(s) not found in SQL placeholders: ${missingOutParams.mkString(", ")}",
          )
        } else {
          stmt.getOutParams(outParamIndexes)
        }
      }
    }
    consumer(result)
  }

  /** Executes a call written as a whole by the user and returns its OUT parameter values (BCKLG-535).
    *
    * `text` may be a JDBC escape form, `{call f({a}, {o})}` or `{ {r} = call f({a}) }`, or a plain `CALL`; the positions of the
    * placeholders come from one reading of the text and serve the binding, the registration and the reading of the OUT
    * parameters alike. The text and the names are checked before a connection is taken, and a refusal reaches `consumer` like
    * any other failure.
    *
    * @param text
    *   the text of the call, with named placeholders `{name}`
    * @param params
    *   IN parameter bindings
    * @param outParams
    *   OUT parameter declarations: name → java.sql.Types constant
    * @param consumer
    *   a callback that will be called synchronously on the same thread the SQL call ran on to receive the result
    */
  private[jdbc] def rawCall[U](text: String, params: Seq[(String, ParamVal)], outParams: Seq[(String, Int)])(
      consumer: Try[Map[String, Any]] => U,
  ): Future[U] = Future {
    val result = for {
      parsed <- Try(RawCallText.parse(text))
      _      <- Try(RawCallText.requireNamesMatch(parsed, params.map(_._1), outParams.map(_._1)))
      out    <- withCallableStatement(parsed, params.toMap, outParams.toMap) { (_, stmt) =>
                  stmt.executeUpdate()
                  stmt.getOutParams(parsed.m.view.filterKeys(name => outParams.exists(_._1 == name)).toMap)
                }
    } yield out
    consumer(result)
  }

  /** Chunks `queries` into runs of adjacent elements sharing the same SQL text, preserving declared order (#82). */
  private def contiguousSqlRuns(queries: Seq[SqlWithParam]): Seq[(String, Seq[SqlWithParam])] =
    queries.foldRight(List.empty[(String, List[SqlWithParam])]) { (query, runs) =>
      runs match {
        case (sql, run) :: tail if sql == query.sql => (sql, query :: run) :: tail
        case _                                      => (query.sql, List(query)) :: runs
      }
    }

  def batch[U](queries: Seq[SqlWithParam])(consumer: Try[Array[Int]] => U): Future[U] = Future {
    val result = withTransaction { (conn, scope) =>
      try {
        val counts = contiguousSqlRuns(queries).foldLeft(Vector.empty[Int]) { case (resultCounts, (sql, group)) =>
          val interpolated = Interpolator.interpolate(sql)
          val batchCounts  = Using.resource(conn.prepareStatement(interpolated.queryString)) { stmt =>
            queryTimeoutSeconds.foreach(stmt.setQueryTimeout)
            group.foreach { query =>
              stmt.setParams(interpolated, query.params.toMap)
              stmt.addBatch()
            }
            stmt.executeBatch()
          }
          resultCounts ++ batchCounts
        }
        conn.commit()
        counts.toArray
      } catch {
        case NonFatal(primary) =>
          scope.rollbackAfter(primary)
          throw primary
      }
    }
    consumer(result)
  }

  def close(): Unit = {
    pool.close()
    blockingPool.shutdown()
    blockingPool.awaitTermination(30, TimeUnit.SECONDS)
  }

  /** Auto-commit scope for a plugin-managed transaction. After a failed rollback the connection is in unknown state and
    * restoring auto-commit would COMMIT the open transaction (JDBC semantics on the false→true transition) — persisting partial
    * work under a KO report. Such a connection is evicted from the pool instead, and the restore is skipped (#84).
    */
  private class TransactionScope(connection: Connection) extends AutoCloseable {
    private val previousAutoCommit = connection.getAutoCommit
    private var broken             = false // scalafix:ok DisableSyntax.var
    connection.setAutoCommit(false)

    /** Roll back after `primary` failed; a rollback failure is suppressed onto `primary`, never thrown. */
    def rollbackAfter(primary: Throwable): Unit =
      try connection.rollback()
      catch {
        case NonFatal(rollbackFailure) =>
          primary.addSuppressed(rollbackFailure)
          broken = true
          try pool.evictConnection(connection)
          catch { case NonFatal(evictFailure) => primary.addSuppressed(evictFailure) }
      }

    override def close(): Unit = if (!broken) connection.setAutoCommit(previousAutoCommit)
  }
}
