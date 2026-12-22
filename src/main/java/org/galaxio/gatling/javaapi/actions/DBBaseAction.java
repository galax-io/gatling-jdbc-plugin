package org.galaxio.gatling.javaapi.actions;

import io.gatling.javaapi.core.internal.Expressions;
import java.util.Arrays;
import static scala.jdk.javaapi.CollectionConverters.asScala;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public final class DBBaseAction{

    private final org.galaxio.gatling.jdbc.actions.actions.DBBaseAction wrapped;

    public DBBaseAction(org.galaxio.gatling.jdbc.actions.actions.DBBaseAction dbBaseAction){
        this.wrapped = dbBaseAction;
    }

    public DBInsertActionValuesStep insertInto(String tableName, String... columns){
        return new DBInsertActionValuesStep(
                wrapped.insertInto(
                        Expressions.toStringExpression(tableName),
                        new org.galaxio.gatling.jdbc.actions.actions.Columns(
                                asScala(
                                        Arrays
                                                .stream(columns)
                                                .toList())
                                        .toSeq()
                        )));
    }

    public DBCallActionParamStep call(String procedureName){
        return new DBCallActionParamStep(wrapped.call(Expressions.toStringExpression(procedureName)));
    }

    /**
     * A call with the text written by the user, the way {@code rawSql(String)} takes a statement.
     *
     * <p>Three forms reach the driver as written, with every {@code {name}} replaced by {@code ?}:
     * <ul>
     *   <li>{@code {call f({a}, {o})}}: the outer braces are kept;</li>
     *   <li>{@code { {r} = call f({a}) }}: the return value gets the name {@code r}, written
     *       {@code {r}}; {@code {? = call f(...)}} is refused;</li>
     *   <li>a plain {@code CALL p({a}, {b})}.</li>
     * </ul>
     *
     * <p>{@code .params(...)} and {@code .outParams(...)} bind the values by the name in braces.
     * The text sets the position of every argument, so the order of a {@code Map} does not matter
     * and {@code Map.of} is fine. Both may be left out; the value of each OUT parameter is stored
     * in the session under its name.
     *
     * <p>The request fails before the database is reached when a placeholder is bound by neither or
     * left without its closing brace, when an IN or OUT name is not in the text, or when a name is both
     * IN and OUT (INOUT is not supported). Write every value as {@code {name}} and bind it:
     * a bare {@code ?} is not searched for and shifts the positions, and Gatling EL
     * ({@code #{...}}) in the text becomes part of the SQL, as in {@code rawSql}.
     *
     * <p>On PostgreSQL a function with OUT parameters is called by {@code {call ...}}, a
     * procedure by {@code CALL}; the order of the OUT placeholders is the order in which the
     * function or procedure declares them.
     *
     * <p>Example:
     * <pre>{@code
     * jdbc("f").rawCall("{call f({a}, {o})}")
     *   .params(Map.of("a", "#{userId}"))
     *   .outParams(Map.of("o", java.sql.Types.INTEGER))
     * }</pre>
     *
     * @param text the text of the call, with named placeholders {@code {name}}
     * @return the builder of the call
     */
    public RawCallActionBuilder rawCall(String text){
        return new RawCallActionBuilder(wrapped.rawCall(Expressions.toStringExpression(text)));
    }

    public RawSqlActionBuilder rawSql(String queryString){
        return new RawSqlActionBuilder(wrapped.rawSql(Expressions.toStringExpression(queryString)));
    }

    public QueryActionParamsStep queryP(String sql){
        return new QueryActionParamsStep(wrapped.queryP(Expressions.toStringExpression(sql)));
    }

    public QueryActionBuilder query(String sql) {
        return new QueryActionBuilder(wrapped.query(Expressions.toStringExpression(sql)));
    }

    public BatchActionBuilder batch(BatchAction... actions) {
        return new BatchActionBuilder(
            wrapped.batch(
                    asScala(Arrays.stream(actions).map(x ->
                                    org.galaxio.gatling.jdbc.internal.BatchBase.toScalaBatch(x))
                            .toList()).toSeq()
            ));
    }
}
