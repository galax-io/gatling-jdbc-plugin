package org.galaxio.gatling.javaapi;

import static scala.jdk.javaapi.CollectionConverters.asScala;

import io.gatling.core.check.Check;
import io.gatling.core.check.CheckBuilder;
import io.gatling.javaapi.core.internal.Expressions;

import org.galaxio.gatling.javaapi.actions.BatchInsertBaseAction;
import org.galaxio.gatling.javaapi.actions.BatchUpdateBaseAction;
import org.galaxio.gatling.javaapi.actions.DBBaseAction;
import org.galaxio.gatling.javaapi.check.simpleCheckType;
import org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilderBase;
import org.galaxio.gatling.jdbc.Predef;
import org.galaxio.gatling.jdbc.actions.actions.Columns;
import org.galaxio.gatling.jdbc.check.JdbcCheckSupport;
import org.galaxio.gatling.jdbc.internal.JdbcCheck;

import scala.collection.immutable.List;
import scala.collection.immutable.Map;

import java.util.Arrays;

import javax.annotation.Nonnull;

public final class JdbcDsl {
    private JdbcDsl() {}

    public static JdbcProtocolBuilderBase DB() {
        return new JdbcProtocolBuilderBase();
    }

    @Nonnull
    public static DBBaseAction jdbc(@Nonnull String name) {
        return new DBBaseAction(Predef.jdbc(Expressions.toStringExpression(name)));
    }

    /** Deprecated typo. Use {@link #insertInto(String, String...)} instead. */
    @Deprecated
    @Nonnull
    public static BatchInsertBaseAction insetInto(@Nonnull String tableName, String... columns) {
        return insertInto(tableName, columns);
    }

    @Nonnull
    public static BatchInsertBaseAction insertInto(@Nonnull String tableName, String... columns) {
        return new BatchInsertBaseAction(
                Predef.insertInto(
                        Expressions.toStringExpression(tableName),
                        new Columns(asScala(Arrays.stream(columns).toList()).toSeq())));
    }

    @Nonnull
    public static BatchUpdateBaseAction update(@Nonnull String tableName) {
        return new BatchUpdateBaseAction(Predef.update(Expressions.toStringExpression(tableName)));
    }

    @Nonnull
    public static Check.Simple<List<Map<String, Object>>> simpleCheck(simpleCheckType checkType) {
        return JdbcCheck.simpleJavaCheck(checkType);
    }

    @Nonnull
    public static CheckBuilder.Final<JdbcCheckSupport.JdbcAllRecordCheckType, List<Map<String, Object>>> allResults() {
        return JdbcCheck.results();
    }
}
