package org.galaxio.gatling.javaapi.actions;

import org.galaxio.gatling.javaapi.internal.Utils;

import java.util.Map;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public class DBCallActionParamStep {
    private final org.galaxio.gatling.jdbc.actions.actions.DBCallActionParamsStep wrapped;

    public DBCallActionParamStep(org.galaxio.gatling.jdbc.actions.actions.DBCallActionParamsStep wrapped){
        this.wrapped = wrapped;
    }

    /**
     * Declare the IN parameters of the stored procedure call.
     *
     * @param values map of parameter name to value
     * @return a new builder with the IN parameters configured
     * @deprecated the order of the arguments is the order of the {@code Map}, and {@code Map.of}
     *             keeps no order, so they may land on the wrong positions. Use
     *             {@code param(String, Object)}, which keeps the order of the calls, or
     *             {@code DBBaseAction.rawCall(String)}, where the text sets the position.
     */
    @Deprecated
    public DBCallActionBuilder params(Map<String, Object> values){
        return new DBCallActionBuilder(wrapped.params(
                Utils.getSeq(values))
        );
    }

    /**
     * Declare the first IN parameter of the stored procedure call, see
     * {@code DBCallActionBuilder.param(String, Object)}.
     *
     * @param name  the name of the parameter, written {@code {name}} in the CALL statement
     * @param value the value, or a Gatling EL expression
     * @return a new builder with the parameter declared
     */
    public DBCallActionBuilder param(String name, Object value){
        return withoutParams().param(name, value);
    }

    /**
     * Declare the first OUT parameter of a stored procedure call that has no IN parameters, see
     * {@code DBCallActionBuilder.outParam(String, int)}.
     *
     * @param name the name of the parameter, written {@code {name}} in the CALL statement
     * @param type the SQL type, a constant of {@link java.sql.Types}
     * @return a new builder with the parameter declared
     */
    public DBCallActionBuilder outParam(String name, int type){
        return withoutParams().outParam(name, type);
    }

    private DBCallActionBuilder withoutParams(){
        return new DBCallActionBuilder(wrapped.params(Utils.getSeq(Map.of())));
    }
}
