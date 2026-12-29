package org.galaxio.gatling.jdbc.db

import org.galaxio.gatling.jdbc.jmh.JmhBenchmark
import org.openjdk.jmh.annotations.Benchmark

class JdbcHotPathBenchmark extends JmhBenchmark {

  private val sampleSql =
    "SELECT * FROM users WHERE id = {id} AND status = 'active' -- {comment}\n AND org = {org} /* {block} */ AND role = {role}"

  @Benchmark
  def validateUnquotedSimple(): Either[InvalidSqlIdentifierException, String] =
    SqlIdentifier.validate("users")

  @Benchmark
  def validateDottedThreeSegments(): Either[InvalidSqlIdentifierException, String] =
    SqlIdentifier.validate("catalog_1.public.user_accounts")

  @Benchmark
  def validateQuotedEscaped(): Either[InvalidSqlIdentifierException, String] =
    SqlIdentifier.validate("\"my.schema\".\"user\"\"table\"")

  @Benchmark
  def validateInvalid(): Either[InvalidSqlIdentifierException, String] =
    SqlIdentifier.validate("users; drop table x")

  @Benchmark
  def interpolateNamedParams(): JDBCClient.Interpolator.InterpolatorCtx =
    JDBCClient.Interpolator.interpolate(sampleSql)
}
