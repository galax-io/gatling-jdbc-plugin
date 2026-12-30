package org.galaxio.gatling.jdbc.db

import org.galaxio.gatling.jdbc.jmh.JmhBenchmark
import org.openjdk.jmh.annotations.Benchmark

class JdbcHotPathBenchmark extends JmhBenchmark {

  var unquotedSimple: String    = "users"
  var dottedThreeSeg: String    = "catalog_1.public.user_accounts"
  var quotedEscaped: String     = "\"my.schema\".\"user\"\"table\""
  var invalidIdent: String      = "users; drop table x"
  var sqlNoParams: String       = "SELECT id, name FROM users WHERE status = 'active'"
  var sqlNamedParams: String    =
    "SELECT * FROM users WHERE id = {id} AND status = 'active' -- {comment}\n AND org = {org} /* {block} */ AND role = {role}"
  var sqlRepeatedParams: String =
    "SELECT * FROM users WHERE id = {id} OR parent_id = {id} OR owner_id = {id} AND tenant = {tenant}"

  @Benchmark
  def validateUnquotedSimple(): Either[InvalidSqlIdentifierException, String] =
    SqlIdentifier.validate(unquotedSimple)

  @Benchmark
  def validateDottedThreeSegments(): Either[InvalidSqlIdentifierException, String] =
    SqlIdentifier.validate(dottedThreeSeg)

  @Benchmark
  def validateQuotedEscaped(): Either[InvalidSqlIdentifierException, String] =
    SqlIdentifier.validate(quotedEscaped)

  @Benchmark
  def validateInvalid(): Either[InvalidSqlIdentifierException, String] =
    SqlIdentifier.validate(invalidIdent)

  @Benchmark
  def interpolateNoParams(): JDBCClient.Interpolator.InterpolatorCtx =
    JDBCClient.Interpolator.interpolate(sqlNoParams)

  @Benchmark
  def interpolateNamedParams(): JDBCClient.Interpolator.InterpolatorCtx =
    JDBCClient.Interpolator.interpolate(sqlNamedParams)

  @Benchmark
  def interpolateRepeatedParams(): JDBCClient.Interpolator.InterpolatorCtx =
    JDBCClient.Interpolator.interpolate(sqlRepeatedParams)
}
