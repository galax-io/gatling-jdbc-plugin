package org.galaxio.gatling.javaapi.actions;

import java.util.Map;

import static org.galaxio.gatling.javaapi.internal.Utils.getSeq;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public class QueryActionParamsStep {
    private final org.galaxio.gatling.jdbc.actions.actions.QueryActionParamsStep wrapped;

    public QueryActionParamsStep(org.galaxio.gatling.jdbc.actions.actions.QueryActionParamsStep wrapped){
        this.wrapped = wrapped;
    }

    public QueryActionBuilder params(Map<String, Object> values){
        return new QueryActionBuilder  (wrapped.params(
                getSeq(values)
        ));
    }
}
