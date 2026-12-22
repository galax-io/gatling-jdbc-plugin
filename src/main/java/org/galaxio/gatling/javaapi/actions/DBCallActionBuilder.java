package org.galaxio.gatling.javaapi.actions;

import io.gatling.javaapi.core.ActionBuilder;
import org.galaxio.gatling.javaapi.internal.Utils;
import scala.jdk.javaapi.CollectionConverters;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public class DBCallActionBuilder implements ActionBuilder {
    private final org.galaxio.gatling.jdbc.actions.actions.DBCallActionBuilder wrapped;

    public DBCallActionBuilder(org.galaxio.gatling.jdbc.actions.actions.DBCallActionBuilder dbCallActionBuilder){
        this.wrapped = dbCallActionBuilder;
    }

    /**
     * Add an IN parameter after the ones already declared.
     *
     * <p>The order of the calls is the order of the arguments of the procedure. A {@code String}
     * value may hold a Gatling EL expression ({@code "#{userId}"}); any other value is bound as it
     * is, and {@code null} binds a SQL NULL.
     *
     * <p>In the text of the call the IN parameters always stand before the OUT parameters, however
     * the calls are mixed. A procedure that declares an OUT parameter before an IN one is called
     * with {@code DBBaseAction.rawCall(String)}.
     *
     * <p>Example:
     * <pre>{@code
     * jdbc("transfer").call("transfer").param("from", 1).param("to", 2)
     * }</pre>
     *
     * @param name  the name of the parameter, written {@code {name}} in the CALL statement
     * @param value the value, or a Gatling EL expression
     * @return a new builder with the parameter added
     */
    public DBCallActionBuilder param(String name, Object value) {
        return new DBCallActionBuilder(wrapped.copy(
                wrapped.requestName(),
                wrapped.procedureName(),
                wrapped.sessionParams().appendedAll(Utils.getSeq(Collections.singletonMap(name, value))).toSeq(),
                wrapped.outParams()));
    }

    /**
     * Add an OUT parameter after the ones already declared.
     *
     * <p>The order of the calls is the order of the OUT parameters of the procedure; on PostgreSQL
     * it matters, because the driver gives the values out by position. After the call the value is
     * stored in the Gatling session under {@code name} (e.g. {@code "#{result}"}).
     *
     * @param name the name of the parameter, written {@code {name}} in the CALL statement
     * @param type the SQL type, a constant of {@link java.sql.Types}
     * @return a new builder with the parameter added
     */
    public DBCallActionBuilder outParam(String name, int type) {
        return new DBCallActionBuilder(wrapped.copy(
                wrapped.requestName(),
                wrapped.procedureName(),
                wrapped.sessionParams(),
                wrapped.outParams().appended(scala.Tuple2.apply(name, (Object) type)).toSeq()));
    }

    /**
     * Declare OUT parameters for the stored procedure call.
     *
     * <p>Each entry maps a parameter name (matching the placeholder in the CALL statement, e.g.
     * {@code {outResult}}) to its SQL type constant from {@link java.sql.Types}.
     *
     * <p>After execution the value returned by the database for each OUT parameter is stored in the
     * Gatling session under the same parameter name, making it available to downstream actions and
     * checks via Gatling EL (e.g. {@code "#{outResult}"}).
     *
     * <p>Example:
     * <pre>{@code
     * jdbc("call my_proc")
     *   .call("MY_PROC")
     *   .params(Map.of("inVal", 42))
     *   .outParams(Map.of("outResult", java.sql.Types.INTEGER))
     * }</pre>
     *
     * @param params map of parameter name to {@link java.sql.Types} constant
     * @return a new builder with OUT parameters configured
     * @deprecated the order of the arguments is the order of the {@code Map}, and {@code Map.of}
     *             keeps no order, so they may land on the wrong positions. Use
     *             {@code outParam(String, int)}, or {@code DBBaseAction.rawCall(String)}, where
     *             the text sets the position.
     */
    @Deprecated
    public DBCallActionBuilder outParams(Map<String, Integer> params) {
        return new DBCallActionBuilder(wrapped.outParams(toOutSeq(params)));
    }

    static scala.collection.immutable.Seq<scala.Tuple2<String, Object>> toOutSeq(Map<String, Integer> params) {
        List<scala.Tuple2<String, Object>> list = new ArrayList<>(params.size());
        for (Map.Entry<String, Integer> e : params.entrySet()) {
            list.add(scala.Tuple2.apply(e.getKey(), (Object) e.getValue()));
        }
        return CollectionConverters.asScala(list).toSeq();
    }

    @Override
    public io.gatling.core.action.builder.ActionBuilder asScala() {
        return this.wrapped;
    }
}
