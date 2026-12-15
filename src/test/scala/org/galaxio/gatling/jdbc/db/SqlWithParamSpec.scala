package org.galaxio.gatling.jdbc.db

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.OptionValues._
import org.scalatest.matchers.should.Matchers

import java.time.LocalDateTime
import java.util.UUID

/** Unit-level regression tests for SQL parameter mapping.
  *
  * Covers `SQL.withParamsMap` type-coercion logic for every `ParamVal` variant. These tests require no database — all
  * assertions are over pure in-memory data structures.
  *
  * Protects against regressions in type-dispatch in `withParamsMap` (wrong ParamVal produced for a Scala type).
  */
class SqlWithParamSpec extends AnyFlatSpec with Matchers {

  // ─── withParamsMap type-coercion ─────────────────────────────────────────────

  "SQL.withParamsMap" should "map Int values to IntParam" in {
    val swp = SQL("SELECT {n}").withParamsMap(Map("n" -> 42))
    swp.params should contain("n" -> IntParam(42))
  }

  it should "map Long values to LongParam" in {
    val swp = SQL("SELECT {n}").withParamsMap(Map("n" -> 42L))
    swp.params should contain("n" -> LongParam(42L))
  }

  it should "map Double values to DoubleParam" in {
    val swp = SQL("SELECT {n}").withParamsMap(Map("n" -> 3.14))
    swp.params should contain("n" -> DoubleParam(3.14))
  }

  it should "map Boolean values to BooleanParam" in {
    val swp = SQL("SELECT {flag}").withParamsMap(Map("flag" -> true))
    swp.params should contain("flag" -> BooleanParam(true))
  }

  it should "map String values to StrParam" in {
    val swp = SQL("SELECT {s}").withParamsMap(Map("s" -> "hello"))
    swp.params should contain("s" -> StrParam("hello"))
  }

  it should "map LocalDateTime values to DateParam" in {
    val dt  = LocalDateTime.of(2024, 1, 15, 10, 30, 0)
    val swp = SQL("SELECT {d}").withParamsMap(Map("d" -> dt))
    swp.params should contain("d" -> DateParam(dt))
  }

  it should "map UUID values to UUIDParam" in {
    val id  = UUID.fromString("550e8400-e29b-41d4-a716-446655440000")
    val swp = SQL("SELECT {id}").withParamsMap(Map("id" -> id))
    swp.params should contain("id" -> UUIDParam(id))
  }

  it should "map BigDecimal and java.sql time values to their typed params" in {
    val ts  = java.sql.Timestamp.valueOf("2026-11-17 12:34:56.123456")
    val d   = java.sql.Date.valueOf("2026-11-17")
    val t   = java.sql.Time.valueOf("12:34:56")
    val jbd = new java.math.BigDecimal("9007199254740993.123456")
    val swp = SQL("SELECT {a}").withParamsMap(Map("jbd" -> jbd, "sbd" -> BigDecimal("1.50"), "ts" -> ts, "d" -> d, "t" -> t))
    swp.params should contain allOf (
      "jbd" -> BigDecimalParam(jbd),
      "sbd" -> BigDecimalParam(new java.math.BigDecimal("1.50")),
      "ts"  -> TimestampParam(
        ts,
      ),
      "d"   -> SqlDateParam(d),
      "t"   -> SqlTimeParam(t),
    )
    swp.params.collectFirst { case ("sbd", BigDecimalParam(v)) => v.scale }.value shouldBe 2
  }

  it should "map null to NullParam" in {
    val swp = SQL("SELECT {x}").withParamsMap(Map("x" -> null))
    swp.params should contain("x" -> NullParam)
  }

  // #93: the "NULL" string sentinel was removed — the literal text "NULL" is now stored as text, never SQL NULL. Only JVM null
  // or an explicit NullParam produces SQL NULL.
  it should "map the literal string 'NULL' to StrParam, not NullParam" in {
    val swp = SQL("SELECT {x}").withParamsMap(Map("x" -> "NULL"))
    swp.params should contain("x" -> StrParam("NULL"))
  }

  // #93 hardening: a ParamVal resolved through the map path must pass through, not become StrParam("NullParam")
  it should "pass an already-bound ParamVal (NullParam) through unchanged" in {
    val swp = SQL("SELECT {x}").withParamsMap(Map("x" -> NullParam))
    swp.params should contain("x" -> NullParam)
  }

  it should "pass an already-bound ParamVal (StrParam) through unchanged" in {
    val swp = SQL("SELECT {x}").withParamsMap(Map("x" -> StrParam("kept")))
    swp.params should contain("x" -> StrParam("kept"))
  }

  it should "fall back to StrParam(toString) for unknown types" in {
    case class Custom(v: Int) { override def toString: String = s"custom-$v" }
    val swp = SQL("SELECT {x}").withParamsMap(Map("x" -> Custom(7)))
    swp.params should contain("x" -> StrParam("custom-7"))
  }

  it should "handle multiple parameters of mixed types in one call" in {
    val swp = SQL("INSERT INTO t (a,b,c) VALUES ({a},{b},{c})")
      .withParamsMap(Map("a" -> 1, "b" -> "two", "c" -> true))
    swp.params.toMap should contain allOf (
      "a" -> IntParam(1),
      "b" -> StrParam("two"),
      "c" -> BooleanParam(true),
    )
  }

  // ─── withParams (explicit ParamVal binding) ───────────────────────────────────

  "SQL.withParams" should "preserve explicitly provided ParamVal values unchanged" in {
    val swp = SQL("SELECT {x}").withParams("x" -> StrParam("raw"))
    swp.params should contain("x" -> StrParam("raw"))
  }

  it should "allow explicit NullParam without using the 'NULL' sentinel string" in {
    val swp = SQL("SELECT {x}").withParams("x" -> NullParam)
    swp.params should contain("x" -> NullParam)
  }

  // ─── withOutParams ────────────────────────────────────────────────────────────

  "SqlWithParam.withOutParams" should "store out-parameter definitions for callable statements" in {
    val base = SQL("CALL proc({p})").withParams("p" -> IntParam(1))
    val swp  = base.withOutParams(Seq("result" -> java.sql.Types.INTEGER))
    swp.outParams should contain("result" -> java.sql.Types.INTEGER)
    swp.params should contain("p" -> IntParam(1))
  }
}
