package org.galaxio.gatling.javaapi.actions;

import org.galaxio.gatling.javaapi.internal.Utils;

import java.util.Map;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public class DBInsertActionValuesStep {
    private final org.galaxio.gatling.jdbc.actions.actions.DBInsertActionValuesStep wrapped;

    public DBInsertActionValuesStep(org.galaxio.gatling.jdbc.actions.actions.DBInsertActionValuesStep wrapped){
        this.wrapped = wrapped;
    }

    public DBInsertActionBuilder values(Map<String, Object> vals){
        return new DBInsertActionBuilder(wrapped.values(
                Utils.getSeq(vals)
        ));
    }
}
