package org.galaxio.gatling.jdbc.db

import scala.annotation.tailrec

/** Thrown when a table/column/procedure identifier fails [[SqlIdentifier.validate]] (#124). The full message embeds the
  * rejected `value` for DEBUG diagnostics; [[safeMessage]] is the value-free variant recorded on the KO/report path (#126, spec
  * 005 FR-007) — the rejected value is feeder-derived and must never reach shared stats/reports.
  */
final class InvalidSqlIdentifierException(val value: String)
    extends IllegalArgumentException(s"Invalid SQL identifier '$value'. ${InvalidSqlIdentifierException.AcceptedForms}") {
  def safeMessage: String = s"Invalid SQL identifier rejected. ${InvalidSqlIdentifierException.AcceptedForms}"
}

object InvalidSqlIdentifierException {
  private[db] val AcceptedForms: String =
    "Accepted forms: unquoted [A-Za-z_][A-Za-z0-9_$]{0,127}, " +
      "ANSI-quoted \"...\" (escape \" by doubling) or backtick-quoted `...` (escape ` by doubling), " +
      "joined by '.' into at most 3 segments; '{', '}' and NUL are never allowed."
}

/** Allowlist validation for SQL identifiers entering statement text (#124, spec 003 identifier-grammar contract).
  *
  * Applied to session-resolved table names (the feeder-reachable input) and to static column names before any SQL is assembled.
  * `{` and `}` are rejected even inside quoted segments: insert/update SQL derives `{column}` parameter placeholders from
  * column names, and a brace inside an identifier would terminate the interpolator's placeholder early.
  */
object SqlIdentifier {

  private val MaxSegments       = 3
  private val UnquotedPattern   = "[A-Za-z_][A-Za-z0-9_$]{0,127}".r
  private val ForbiddenAnywhere = Set('\u0000', '{', '}')

  def validate(value: String): Either[InvalidSqlIdentifierException, String] =
    if (isValid(value)) Right(value) else Left(new InvalidSqlIdentifierException(value))

  def isValid(value: String): Boolean =
    Option(value).exists { text =>
      text.nonEmpty && !text.exists(ForbiddenAnywhere) &&
      splitSegments(text).exists(segments => segments.sizeIs <= MaxSegments && segments.forall(validSegment))
    }

  /** Splits on `.` while treating dots inside quoted segments as data; None on structurally broken input (unbalanced quotes,
    * leading/trailing/double dots, trailing garbage after a closing quote).
    */
  private def splitSegments(value: String): Option[List[String]] = {
    @tailrec
    def from(start: Int, segments: List[String]): Option[List[String]] =
      segmentEnd(value, start).filter(_ > start) match {
        case None      => None
        case Some(end) =>
          val split = value.substring(start, end) :: segments
          if (end == value.length) Some(split.reverse)
          else if (value.charAt(end) == '.' && end + 1 < value.length) from(end + 1, split)
          else None
      }

    from(0, Nil)
  }

  /** The index right after the segment that begins at `start`; None for a quoted segment that is never closed. */
  private def segmentEnd(value: String, start: Int): Option[Int] =
    value.charAt(start) match {
      case quote @ ('"' | '`') => closingQuoteEnd(value, quote, start + 1)
      case _                   =>
        val dot = value.indexOf('.', start)
        Some(if (dot >= 0) dot else value.length)
    }

  /** A doubled quote is an escaped one and does not close the segment. */
  @tailrec
  private def closingQuoteEnd(value: String, quote: Char, from: Int): Option[Int] =
    value.indexOf(quote.toInt, from) match {
      case -1                                                           => None
      case at if at + 1 < value.length && value.charAt(at + 1) == quote => closingQuoteEnd(value, quote, at + 2)
      case at                                                           => Some(at + 1)
    }

  private def validSegment(segment: String): Boolean =
    segment.head match {
      case '"' => validQuoted(segment, '"')
      case '`' => validQuoted(segment, '`')
      case _   => UnquotedPattern.matches(segment)
    }

  /** Doubling is the only escape: after removing doubled quotes no lone quote may remain. */
  private def validQuoted(segment: String, quote: Char): Boolean =
    segment.length >= 3 && segment.last == quote &&
      !segment.substring(1, segment.length - 1).replace(s"$quote$quote", "").contains(quote)
}
